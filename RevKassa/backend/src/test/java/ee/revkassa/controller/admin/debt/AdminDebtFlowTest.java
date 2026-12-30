package ee.revkassa.controller.admin.debt;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.MainUnitEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.purchase.PaymentMethodEnum;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.purchase.PurchaseStatusEnum;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.service.AccountPosting;
import ee.revkassa.service.AccountService;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B59: who owes and how much (docs/LAEKURI-TABEL.md 5): who is listed, the totals, one member's open claims and bar, and
 * the treasurer's comment. The cities are new, so nothing else is in their totals. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminDebtFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private AccountService accountService;
    @Autowired
    private Clock clock;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;
    private City city;
    private City other;
    private LocalDate today;

    @BeforeEach
    void createCities() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        city = testData.city("Linn " + UUID.randomUUID(), true);
        other = testData.city("Teine " + UUID.randomUUID(), true);
        today = LocalDate.now(clock);
        forget();
    }

    @AfterEach
    void balancesMatchClaimsAndReceipts() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    // ---- who is listed ----

    @Test
    void withoutDebt_onlyActiveUnitIsListed() throws Exception {
        member("Aktiivne", MainUnitEnum.ACTIVE);
        member("Vilistlane", MainUnitEnum.ALUMNI);
        member("Üksuseta", null);

        assertThat(listedIn(city)).containsExactly("Aktiivne");
    }

    @Test
    void alumniAndMembersWithoutUnit_areListedWithDebtOrPrepayment() throws Exception {
        claim(member("Võlgu", MainUnitEnum.ALUMNI), city, 1000, today);
        receive(member("Ettemaks", MainUnitEnum.ALUMNI), city, 500);
        claim(member("Üksuseta", null), city, 1000, today);
        Member settled = member("Tasutud", MainUnitEnum.ALUMNI);
        claim(settled, city, 1000, today);
        receive(settled, city, 1000);

        assertThat(listedIn(city)).containsExactlyInAnyOrder("Võlgu", "Ettemaks", "Üksuseta");
    }

    @Test
    void openClaimWithBalanceZero_keepsAlumnusListed() throws Exception {
        Member alumnus = member("Parandusega", MainUnitEnum.ALUMNI);
        claim(alumnus, city, 1000, today);
        claim(alumnus, city, -1000, today);

        send(debts(city), adminSession)
                .andExpect(jsonPath("$.members[0].owedCents").value(0))
                .andExpect(jsonPath("$.members[0].openClaimCount").value(1))
                .andExpect(jsonPath("$.debtorCount").value(0));
    }

    @Test
    void resignedAndDeceased_areOnlyInTheFormerNumbers() throws Exception {
        Member resigned = member("Välja arvatud", MainUnitEnum.ALUMNI);
        Member deceased = member("Surnud", MainUnitEnum.ACTIVE);
        Member prepaid = member("Ettemaksuga", MainUnitEnum.ALUMNI);
        claim(resigned, city, 1000, today.minusDays(60));
        claim(deceased, city, 500, today.minusDays(60));
        receive(prepaid, city, 300);
        change(resigned, member -> member.setResigned(true));
        change(deceased, member -> member.setDeceased(true));
        change(prepaid, member -> member.setResigned(true));

        send(debts(city), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.members").isEmpty())
                .andExpect(jsonPath("$.memberCount").value(0))
                .andExpect(jsonPath("$.openClaimCount").value(0))
                .andExpect(jsonPath("$.debtCents").value(0))
                .andExpect(jsonPath("$.overdueCents").value(0))
                .andExpect(jsonPath("$.formerDebtorCount").value(2))
                .andExpect(jsonPath("$.formerDebtCents").value(1500));
        send(debt(resigned, city), adminSession).andExpect(jsonPath("$.claims.length()").value(1));
    }

    @Test
    void list_isSortedByRegisterName() throws Exception {
        change(member("Zoe Aas", MainUnitEnum.ACTIVE), member -> member.setRegisterName("aas, Zoe " + UUID.randomUUID()));
        member("Berta", MainUnitEnum.ACTIVE);
        change(member("Anna Cesar", MainUnitEnum.ACTIVE), member -> member.setRegisterName("Cesar, Anna " + UUID.randomUUID()));

        assertThat(listedIn(city)).containsExactly("Zoe Aas", "Berta", "Anna Cesar");
    }

    // ---- totals ----

    @Test
    void totals_countDebtsWithoutPrepayments_andDueTodayIsNotOverdue() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);
        claim(anna, city, 1000, today.minusDays(22));
        claim(anna, city, 2000, today.minusDays(21));
        receive(anna, city, 400);
        claim(member("Boris", MainUnitEnum.ALUMNI), city, 700, today);
        receive(member("Carl", MainUnitEnum.ACTIVE), city, 5000);

        send(debts(city), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.memberCount").value(3))
                .andExpect(jsonPath("$.debtorCount").value(2))
                .andExpect(jsonPath("$.openClaimCount").value(3))
                .andExpect(jsonPath("$.debtCents").value(3300))
                .andExpect(jsonPath("$.overdueCents").value(600))
                .andExpect(jsonPath("$.formerDebtorCount").value(0))
                .andExpect(jsonPath("$.members[0].memberName").value("Anna"))
                .andExpect(jsonPath("$.members[0].owedCents").value(2600))
                .andExpect(jsonPath("$.members[0].overdueCents").value(600))
                .andExpect(jsonPath("$.members[0].mainUnit").value("ACTIVE"))
                .andExpect(jsonPath("$.members[0].levelName").isNotEmpty())
                .andExpect(jsonPath("$.members[2].owedCents").value(-5000));
    }

    @Test
    void ibans_areTheCitysOwn_orEveryActiveCitys() throws Exception {
        Organisation organisation = new Organisation();
        organisation.setCity(entityManager.find(City.class, city.getId()));
        organisation.setIban("EE382200221020145685");
        entityManager.persist(organisation);
        forget();

        send(debts(city), adminSession)
                .andExpect(jsonPath("$.ibans.length()").value(1))
                .andExpect(jsonPath("$.ibans[0].cityName").value(city.getName()))
                .andExpect(jsonPath("$.ibans[0].iban").value("EE382200221020145685"));
        List<Integer> cityIds = JsonPath.read(bodyOf(send(get("/api/admin/debts"), adminSession)), "$.ibans[*].cityId");
        assertThat(cityIds).contains(city.getId().intValue()).hasSizeGreaterThan(1);
    }

    // ---- cities ----

    @Test
    void cityList_hasItsOwnMembers_andThoseWithRowsThere() throws Exception {
        claim(member("Nõudega", MainUnitEnum.ALUMNI), other, 100, today);
        receive(member("Laekumisega", MainUnitEnum.ALUMNI), other, 100);
        buy(member("Baariga", MainUnitEnum.ALUMNI), other, 100, "2026-03-05T12:00:00Z");
        member("Ainult kodus", MainUnitEnum.ACTIVE);

        assertThat(listedIn(other)).containsExactlyInAnyOrder("Nõudega", "Laekumisega", "Baariga");
        assertThat(listedIn(city)).containsExactly("Ainult kodus");
    }

    @Test
    void allCities_addUpTheMembersBalances_butKeepOpenClaims() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ALUMNI);
        claim(anna, city, 1000, today.minusDays(60));
        receive(anna, other, 1000);

        send(debt(anna, city), adminSession).andExpect(jsonPath("$.member.owedCents").value(1000));
        send(debt(anna, other), adminSession).andExpect(jsonPath("$.member.owedCents").value(-1000))
                .andExpect(jsonPath("$.claims").isEmpty());
        send(get("/api/admin/debts/" + anna.getId()), adminSession)
                .andExpect(jsonPath("$.member.owedCents").value(0))
                .andExpect(jsonPath("$.member.openClaimCount").value(1))
                .andExpect(jsonPath("$.member.overdueCents").value(1000))
                .andExpect(jsonPath("$.claims[0].cityName").value(city.getName()));
        assertThat(JsonPath.<List<Integer>>read(bodyOf(send(get("/api/admin/debts"), adminSession)), "$.members[*].memberId"))
                .contains(anna.getId().intValue());
    }

    // ---- one member ----

    @Test
    void detail_listsOpenClaims_andBarByMonthInTallinnTime() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);
        claim(anna, city, 500, today.minusDays(60));
        buy(anna, city, 300, "2026-02-10T12:00:00Z");
        buy(anna, city, 200, "2026-02-20T12:00:00Z");
        // Still February in UTC, already March in Tallinn
        buy(anna, city, 150, "2026-02-28T22:30:00Z");
        claim(anna, city, 1000, today.minusDays(60));
        receive(anna, city, 900);

        send(debt(anna, city), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.member.owedCents").value(1250))
                .andExpect(jsonPath("$.member.openClaimCount").value(1))
                .andExpect(jsonPath("$.member.overdueCents").value(1000))
                .andExpect(jsonPath("$.claims.length()").value(1))
                .andExpect(jsonPath("$.claims[0].amountCents").value(1000))
                .andExpect(jsonPath("$.claims[0].remainingCents").value(1000))
                .andExpect(jsonPath("$.claims[0].status").value("OPEN"))
                .andExpect(jsonPath("$.barMonths.length()").value(2))
                .andExpect(jsonPath("$.barMonths[0].month").value("2026-02"))
                .andExpect(jsonPath("$.barMonths[0].amountCents").value(500))
                .andExpect(jsonPath("$.barMonths[0].remainingCents").value(100))
                .andExpect(jsonPath("$.barMonths[0].status").value("PARTLY_SETTLED"))
                .andExpect(jsonPath("$.barMonths[1].month").value("2026-03"))
                .andExpect(jsonPath("$.barMonths[1].status").value("OPEN"));
    }

    @Test
    void onlyBarDebt_isADebtWithoutOpenClaimsOrOverdue() throws Exception {
        buy(member("Anna", MainUnitEnum.ALUMNI), city, 300, "2026-01-10T12:00:00Z");

        send(debts(city), adminSession)
                .andExpect(jsonPath("$.debtorCount").value(1))
                .andExpect(jsonPath("$.debtCents").value(300))
                .andExpect(jsonPath("$.openClaimCount").value(0))
                .andExpect(jsonPath("$.overdueCents").value(0));
    }

    @Test
    void unknownMemberOrCity_andMemberOfAnotherCity_are404() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);

        assertError(send(get("/api/admin/debts/0"), adminSession), 404, 101);
        assertError(send(debt(anna, other), adminSession), 404, 101);
        assertError(send(get("/api/admin/debts").param("cityId", "0"), adminSession), 404, 101);
        assertError(send(get("/api/admin/debts/" + anna.getId()).param("cityId", "0"), adminSession), 404, 101);
        assertError(comment(anna, other, "{\"comment\":\"x\",\"version\":" + version(anna) + "}", adminSession), 404, 101);
    }

    // ---- comment ----

    @Test
    void comment_isSavedAndLogged_andAStaleVersionIsRefused() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);
        long version = version(anna);

        comment(anna, city, "{\"comment\":\" Maksab mais \",\"agreement\":\"50 € kuus\",\"version\":" + version + "}", adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment").value("Maksab mais"))
                .andExpect(jsonPath("$.agreement").value("50 € kuus"))
                .andExpect(jsonPath("$.version").value(version + 1));
        assertError(comment(anna, city, "{\"comment\":\"vana\",\"version\":" + version + "}", adminSession), 409, 105);
        comment(anna, city, "{\"comment\":\"  \",\"agreement\":\"50 € kuus\",\"version\":" + (version + 1) + "}", adminSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.comment").isEmpty());

        assertThat(entityManager.createQuery("select a.details from AuditLog a where a.actor.id = :admin and a.targetId = :member "
                        + "and cast(a.action as string) = 'MEMBER_UPDATED' order by a.id", String.class)
                .setParameter("admin", admin.getId()).setParameter("member", anna.getId()).getResultList())
                .containsExactly("kokkulepe – → 50 € kuus; laekuri kommentaar – → Maksab mais", "laekuri kommentaar Maksab mais → –");
    }

    @Test
    void comment_tooLongOrWithoutVersion_is400() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);

        assertError(comment(anna, city, "{\"comment\":\"" + "x".repeat(1001) + "\",\"version\":0}", adminSession), 400, 103);
        assertError(comment(anna, city, "{\"comment\":\"x\"}", adminSession), 400, 103);
    }

    // ---- rights ----

    @Test
    void oneCitysTreasurer_seesAndChangesOnlyThatCity() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);
        MockHttpSession session = treasurerSession(city, PermissionLevelEnum.EDIT);
        String body = "{\"comment\":\"x\",\"version\":" + version(anna) + "}";

        send(debts(city), session).andExpect(status().isOk());
        send(debt(anna, city), session).andExpect(status().isOk());
        assertError(send(debts(other), session), 403, 167);
        assertError(send(get("/api/admin/debts"), session), 403, 167);
        assertError(send(get("/api/admin/debts/" + anna.getId()), session), 403, 167);
        assertError(comment(anna, other, body, session), 403, 167);
        assertError(sendJson(put("/api/admin/debts/" + anna.getId() + "/comment"), session, body), 403, 167);
        comment(anna, city, body, session).andExpect(status().isOk());
    }

    @Test
    void viewer_readsButCannotComment_andOnlyAllCitiesRoleSeesEveryCity() throws Exception {
        Member anna = member("Anna", MainUnitEnum.ACTIVE);
        MockHttpSession session = treasurerSession(null, PermissionLevelEnum.VIEW);

        send(get("/api/admin/debts"), session).andExpect(status().isOk());
        assertError(comment(anna, city, "{\"comment\":\"x\",\"version\":" + version(anna) + "}", session), 403, 167);
    }

    // ---- requests ----

    private static MockHttpServletRequestBuilder debts(City city) {
        return in(city, get("/api/admin/debts"));
    }

    private static MockHttpServletRequestBuilder debt(Member of, City city) {
        return in(city, get("/api/admin/debts/" + of.getId()));
    }

    private List<String> listedIn(City city) throws Exception {
        return JsonPath.read(bodyOf(send(debts(city), adminSession)), "$.members[*].memberName");
    }

    private ResultActions comment(Member of, City city, String body, MockHttpSession session) throws Exception {
        return sendJson(in(city, put("/api/admin/debts/" + of.getId() + "/comment")), session, body);
    }

    // Due 21 days later
    private void claim(Member of, City city, long amountCents, LocalDate date) throws Exception {
        bodyOf(sendJson(in(city, post("/api/admin/claims")), adminSession, "{\"claims\":[{\"memberId\":" + of.getId() + ",\"amountCents\":"
                + amountCents + ",\"description\":\"Rent\",\"claimDate\":\"" + date + "\"}]}"));
    }

    private void receive(Member from, City city, long amountCents) throws Exception {
        bodyOf(sendJson(in(city, post("/api/admin/receipts")), adminSession, "{\"receipts\":[{\"memberId\":" + from.getId() + ",\"amountCents\":"
                + amountCents + ",\"receiptDate\":\"2026-04-01\"}]}"));
    }

    private void buy(Member buyer, City city, long totalCents, String time) {
        Member member = entityManager.find(Member.class, buyer.getId());
        Purchase purchase = new Purchase();
        purchase.setMember(member);
        purchase.setCity(entityManager.find(City.class, city.getId()));
        purchase.setTotalCents(totalCents);
        purchase.setStatus(PurchaseStatusEnum.COMPLETED);
        purchase.setPaymentMethod(PaymentMethodEnum.BALANCE);
        purchase.setCreatedAt(OffsetDateTime.parse(time));
        entityManager.persist(purchase);
        accountService.post(AccountPosting.purchase(member, totalCents, purchase));
        forget();
    }

    // ---- helpers ----

    // Lives in the new city
    private Member member(String name, MainUnitEnum unit) {
        Member created = testSessions.createMember(MemberRoleEnum.MEMBER);
        change(created, member -> {
            member.setDisplayName(name);
            member.setMainUnit(unit);
            member.setHomeCity(entityManager.find(City.class, city.getId()));
        });
        return created;
    }

    private void change(Member of, Consumer<Member> change) {
        entityManager.flush();
        change.accept(entityManager.find(Member.class, of.getId()));
        forget();
    }

    private long version(Member of) {
        return entityManager.find(Member.class, of.getId()).getVersion();
    }

    // null = a role for every city
    private MockHttpSession treasurerSession(City city, PermissionLevelEnum level) throws Exception {
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        MockHttpSession session = testSessions.passwordSession(treasurer);
        Role role = new Role();
        role.setName("Laekur " + UUID.randomUUID());
        role.setCity(city == null ? null : entityManager.find(City.class, city.getId()));
        role.getPermissions().put(AdminPageEnum.DEBTS, level);
        role.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(role);
        entityManager.persist(new MemberRole(treasurer.getId(), role.getId()));
        forget();
        return session;
    }

    private static MockHttpServletRequestBuilder in(City city, MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(session));
        forget();
        return result;
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, MockHttpSession session, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body), session);
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    private static void assertError(ResultActions result, int httpStatus, int errorCode) throws Exception {
        result.andExpect(status().is(httpStatus)).andExpect(jsonPath("$.errorCode").value(errorCode));
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
