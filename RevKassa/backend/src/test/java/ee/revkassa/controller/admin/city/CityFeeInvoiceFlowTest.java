package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.service.AccountPosting;
import ee.revkassa.service.AccountService;
import ee.revkassa.service.MembershipChargeService;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B52d: every city sets its own monthly fees and sends its own invoices. A member pays the fees of their home city,
 * and an invoice carries its city's payee and IBAN. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class CityFeeInvoiceFlowTest {

    private static final String HOME_IBAN = "EE471000001020145685";
    private static final String OTHER_IBAN = "EE382200221020145685";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private MembershipChargeService membershipChargeService;
    @Autowired
    private AccountService accountService;
    @Autowired
    private FakeMailer fakeMailer;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private Clock clock;

    private Member admin;
    private MockHttpSession adminSession;
    private City home;
    private City other;
    private Member homeMember;
    private Member otherMember;
    // Next month: members made here joined before it, and nobody is charged for it yet
    private YearMonth month;

    // Two members on the same level, one in each city; the other city is new, so it has no fees or invoices
    @BeforeEach
    void createTwoCitiesWithAMemberEach() throws Exception {
        month = YearMonth.now(clock).plusMonths(1);
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        homeMember = testSessions.createMember(MemberRoleEnum.MEMBER);
        otherMember = testSessions.createMember(MemberRoleEnum.MEMBER);
        home = homeMember.getHomeCity();
        other = createCityAsAdmin();
        moveTo(other, otherMember);
        setPaymentDetails(home, "Kodulinna ühing", HOME_IBAN);
        setPaymentDetails(other, "Teise linna ühing", OTHER_IBAN);
        fakeMailer.clear();
    }

    // ---- fees ----

    @Test
    void savingFees_changesOnlyThatCityAndIsLoggedThere() throws Exception {
        saveLevelFee(home, 500).andExpect(status().isOk());

        saveLevelFee(other, 900).andExpect(status().isOk());

        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
        assertThat(upcomingLevelFeesIn(home)).containsExactly(500);
        assertThat(upcomingLevelFeesIn(other)).containsExactly(900);
    }

    @Test
    void monthlyFee_isTheHomeCitys() throws Exception {
        saveLevelFee(home, 500);
        saveLevelFee(other, 900);

        charge(homeMember);
        charge(otherMember);

        assertThat(chargeOf(homeMember).getAmountCents()).isEqualTo(500);
        assertThat(chargeOf(otherMember).getAmountCents()).isEqualTo(900);
        assertThat(chargeOf(otherMember).getCity().getId()).isEqualTo(other.getId());
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
        assertThat(chargedMemberIdsIn(home)).contains(id(homeMember)).doesNotContain(id(otherMember));
        assertThat(chargedMemberIdsIn(other)).containsExactly(id(otherMember));
    }

    @Test
    void newCity_chargesNothingUntilItsFeeIsSet() throws Exception {
        saveLevelFee(home, 500);

        assertThat(charge(otherMember)).isFalse();

        saveLevelFee(other, 900);
        assertThat(charge(otherMember)).isTrue();
    }

    @Test
    void movedMember_isNotChargedAgainAndTheFeeStaysInTheOldCity() throws Exception {
        saveLevelFee(home, 500);
        saveLevelFee(other, 900);
        charge(homeMember);

        moveTo(other, homeMember);

        assertThat(charge(homeMember)).isFalse();
        assertThat(chargedMemberIdsIn(home)).contains(id(homeMember));
        assertThat(chargedMemberIdsIn(other)).isEmpty();
        sendJson(post("/api/admin/fees/charges/" + chargeOf(homeMember).getId() + "/waive"), "{\"note\":\"kolis\"}")
                .andExpect(status().isOk());
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(home.getId());
    }

    @Test
    void chargedMonth_locksTheFeeOnlyInThatCity() throws Exception {
        saveLevelFee(home, 500);
        charge(homeMember);

        saveLevelFee(home, 600).andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(140));
        saveLevelFee(other, 900).andExpect(status().isOk());
    }

    @Test
    void clubFee_isTheHomeCitysAndCountsItsMembers() throws Exception {
        joinClub(homeMember);
        joinClub(otherMember);
        saveClubFee(home, 3500).andExpect(status().isOk());

        // The new city has no club fee yet, whatever its level fee
        saveLevelFee(other, 900);
        assertThat(charge(otherMember)).isFalse();
        saveClubFee(other, 2000).andExpect(status().isOk())
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.history.length()").value(1));
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());

        charge(homeMember);
        charge(otherMember);
        assertThat(chargeOf(homeMember).getAmountCents()).isEqualTo(3500);
        assertThat(chargeOf(otherMember).getAmountCents()).isEqualTo(2000);
    }

    @Test
    void chargedClubMonth_locksTheClubFeeOnlyInThatCity() throws Exception {
        joinClub(homeMember);
        saveClubFee(home, 3500);
        charge(homeMember);

        saveClubFee(home, 4000).andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(140));
        saveClubFee(other, 2000).andExpect(status().isOk());
    }

    // ---- invoices ----

    @Test
    void invoice_hasItsCitysPayeeIbanAndNumbering() throws Exception {
        owe(homeMember, 1000);
        owe(otherMember, 2000);

        sendInvoice(home, homeMember).andExpect(jsonPath("$[0].status").value("SENT"));
        assertThat(fakeMailer.last().body()).contains("Kodulinna ühing").doesNotContain("Teise linna ühing");
        sendInvoice(other, otherMember).andExpect(jsonPath("$[0].status").value("SENT"))
                .andExpect(jsonPath("$[0].invoice.number").value(YearMonth.now(clock).getYear() + "-0001"));

        String otherEmail = withoutSpaces(fakeMailer.last().body());
        assertThat(otherEmail).contains(OTHER_IBAN).doesNotContain(HOME_IBAN);
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @Test
    void invoices_andCandidates_areListedPerCity() throws Exception {
        owe(homeMember, 1000);
        owe(otherMember, 2000);
        sendInvoice(home, homeMember);
        sendInvoice(other, otherMember);

        assertThat(idsIn(in(other, get("/api/admin/invoices")), "$.invoices[*].memberId")).containsExactly(id(otherMember));
        assertThat(idsIn(in(home, get("/api/admin/invoices")), "$.invoices[*].memberId"))
                .contains(id(homeMember)).doesNotContain(id(otherMember));
        assertThat(idsIn(in(other, get("/api/admin/invoices/candidates")), "$[*].memberId")).containsExactly(id(otherMember));
        assertThat(idsIn(in(home, get("/api/admin/invoices/candidates")), "$[*].memberId"))
                .contains(id(homeMember)).doesNotContain(id(otherMember));
    }

    @Test
    void invoice_fromACityTheMemberDoesNotOwe_isSkippedAndNothingIsSent() throws Exception {
        owe(homeMember, 1000);

        sendInvoice(other, homeMember)
                .andExpect(jsonPath("$[0].status").value("SKIPPED"))
                .andExpect(jsonPath("$[0].skipReason").value("NOT_IN_DEBT"));
        send(in(other, get("/api/admin/invoices/preview")).param("memberId", homeMember.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(146));

        assertThat(fakeMailer.sent()).isEmpty();
    }

    @Test
    void invoice_cityWithoutIban_returns404ThereOnly() throws Exception {
        setPaymentDetails(other, null, null);
        owe(homeMember, 1000);
        owe(otherMember, 2000);

        sendInvoice(other, otherMember).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value(131));
        sendInvoice(home, homeMember).andExpect(jsonPath("$[0].status").value("SENT"));
    }

    @Test
    void resend_usesTheInvoicesOwnCity() throws Exception {
        long invoiceId = failedInvoiceOfOtherMember();

        // No cityId, which would otherwise mean the first city
        send(post("/api/admin/invoices/" + invoiceId + "/resend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"));

        assertThat(withoutSpaces(fakeMailer.last().body())).contains(OTHER_IBAN);
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @Test
    void resend_afterTheMemberMoved_stillAsksForTheOldCitysDebt() throws Exception {
        long invoiceId = failedInvoiceOfOtherMember();
        moveTo(home, otherMember);

        send(post("/api/admin/invoices/" + invoiceId + "/resend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"));

        assertThat(withoutSpaces(fakeMailer.last().body())).contains(OTHER_IBAN);
    }

    // ---- unknown city ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/admin/fees", "/api/admin/fees/club", "/api/admin/fees/charges", "/api/admin/invoices",
            "/api/admin/invoices/candidates", "/api/admin/invoices/preview?memberId=1"})
    void adminPages_unknownCity_return404(String path) throws Exception {
        send(get(path).param("cityId", String.valueOf(Long.MAX_VALUE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));
    }

    @ParameterizedTest
    @ValueSource(strings = {"fees|{\"validFrom\":\"MONTH\",\"fees\":[{\"levelId\":LEVEL,\"amountCents\":1}]}",
            "fees/club|{\"validFrom\":\"MONTH\",\"amountCents\":1}", "invoices|{\"memberIds\":[1]}"})
    void adminChanges_unknownCity_return404(String pathAndBody) throws Exception {
        String[] parts = pathAndBody.split("\\|");
        String body = parts[1].replace("MONTH", month.toString()).replace("LEVEL", homeMember.getLevel().getId().toString());

        sendJson(post("/api/admin/" + parts[0]).param("cityId", String.valueOf(Long.MAX_VALUE)), body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));
    }

    // ---- helpers ----

    // Through the API, so the city gets everything a new city gets
    private City createCityAsAdmin() throws Exception {
        String json = bodyOf(sendJson(post("/api/admin/cities"), "{\"name\":\"Tartu " + UUID.randomUUID() + "\"}")
                .andExpect(status().isCreated()));
        return entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
    }

    private void moveTo(City city, Member member) {
        entityManager.find(Member.class, member.getId()).setHomeCity(entityManager.find(City.class, city.getId()));
        forget();
    }

    private void joinClub(Member member) {
        entityManager.find(Member.class, member.getId()).setFlatFeeClub(true);
        forget();
    }

    private void setPaymentDetails(City city, String name, String iban) {
        entityManager.createQuery("update Organisation o set o.name = :name, o.iban = :iban where o.city.id = :id")
                .setParameter("name", name).setParameter("iban", iban).setParameter("id", city.getId()).executeUpdate();
        forget();
    }

    private ResultActions saveLevelFee(City city, long amountCents) throws Exception {
        return sendJson(in(city, post("/api/admin/fees")), "{\"validFrom\":\"" + month + "\",\"fees\":[{\"levelId\":"
                + homeMember.getLevel().getId() + ",\"amountCents\":" + amountCents + "}]}");
    }

    private ResultActions saveClubFee(City city, long amountCents) throws Exception {
        return sendJson(in(city, post("/api/admin/fees/club")),
                "{\"validFrom\":\"" + month + "\",\"amountCents\":" + amountCents + "}");
    }

    private List<Integer> upcomingLevelFeesIn(City city) throws Exception {
        return idsIn(in(city, get("/api/admin/fees")),
                "$[?(@.levelId == " + homeMember.getLevel().getId() + ")].upcoming.amountCents");
    }

    private boolean charge(Member member) {
        boolean charged = membershipChargeService.chargeMember(member.getId(), month);
        forget();
        return charged;
    }

    private MembershipCharge chargeOf(Member member) {
        return entityManager.createQuery("select c from MembershipCharge c where c.member.id = :id", MembershipCharge.class)
                .setParameter("id", member.getId()).getSingleResult();
    }

    private List<Integer> chargedMemberIdsIn(City city) throws Exception {
        return idsIn(in(city, get("/api/admin/fees/charges")).param("month", month.toString()), "$.charges[*].memberId");
    }

    private void owe(Member member, long debtCents) {
        Member debtor = entityManager.find(Member.class, member.getId());
        accountService.post(AccountPosting.adjustment(debtor, debtor.getHomeCity(), -debtCents,
                "võlg", entityManager.find(Member.class, admin.getId())));
        forget();
    }

    private ResultActions sendInvoice(City city, Member member) throws Exception {
        return sendJson(in(city, post("/api/admin/invoices")), "{\"memberIds\":[" + member.getId() + "]}");
    }

    private long failedInvoiceOfOtherMember() throws Exception {
        owe(otherMember, 2000);
        fakeMailer.failNextSend();
        String json = bodyOf(sendInvoice(other, otherMember).andExpect(jsonPath("$[0].status").value("FAILED")));
        return ((Number) JsonPath.read(json, "$[0].invoice.invoiceId")).longValue();
    }

    // The email groups the IBAN by four
    private static String withoutSpaces(String text) {
        return text.replaceAll("[ \\u00A0]", "");
    }

    private AuditLog lastLogEntry() {
        return entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(1).getSingleResult();
    }

    private static int id(Member member) {
        return Math.toIntExact(member.getId());
    }

    private static MockHttpServletRequestBuilder in(City city, MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
    }

    private List<Integer> idsIn(MockHttpServletRequestBuilder request, String path) throws Exception {
        return JsonPath.read(bodyOf(send(request).andExpect(status().isOk())), path);
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(adminSession));
        forget();
        return result;
    }

    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
