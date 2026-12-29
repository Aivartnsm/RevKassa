package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.service.MembershipChargeService;
import ee.revkassa.service.StockMove;
import ee.revkassa.service.StockService;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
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
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B53: a member has a separate balance in every city. Each posting goes to the city it comes from, and nothing done in
 * one city changes the balance in another. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class CityBalanceFlowTest {

    private static final int START_STOCK = 20;
    private static final String UNKNOWN_CITY = String.valueOf(Long.MAX_VALUE);
    private static final String HOME_IBAN = "EE471000001020145685";
    private static final String OTHER_IBAN = "EE382200221020145685";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private StockService stockService;
    @Autowired
    private DeviceService deviceService;
    @Autowired
    private MembershipChargeService membershipChargeService;
    @Autowired
    private FakeMailer fakeMailer;
    @Autowired
    private Clock clock;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private Member member;
    private MockHttpSession adminSession;
    private MockHttpSession memberSession;
    private City home;
    private City other;
    private Product otherBeer;

    // The member lives in the home city; the other city is new, so nobody has a balance there yet
    @BeforeEach
    void createTwoCities() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        memberSession = testSessions.passwordSession(member);
        home = member.getHomeCity();
        other = createCityAsAdmin();
        otherBeer = testData.product("Teise linna õlu", 400, 900, true, other);
        stockService.move(StockMove.delivery(otherBeer, START_STOCK, null, null, admin));
        setIban(home, HOME_IBAN);
        setIban(other, OTHER_IBAN);
        fakeMailer.clear();
    }

    @AfterEach
    void everyBalanceIsTheSumOfItsLedgerRows() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
    }

    // ---- purchases ----

    @AfterEach
    void balancesMatchClaimsAndReceipts() {
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    @Test
    void purchaseInAnotherCity_leavesTheHomeBalanceAlone_andUndoGivesItBackThere() throws Exception {
        adjust(home, 1000);

        buyInOther().andExpect(status().isCreated()).andExpect(jsonPath("$.balanceCents").value(-400));
        assertThat(balanceIn(other)).isEqualTo(-400);
        assertThat(balanceIn(home)).isEqualTo(1000);

        // Undone without naming the city, as from the home city
        send(post("/api/purchases/" + onlyPurchaseId() + "/undo"), memberSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.balanceCents").value(0));
        assertThat(balanceIn(other)).isZero();
        assertThat(balanceIn(home)).isEqualTo(1000);
    }

    @Test
    void me_listsEveryCitysBalance_andShowsTheOneOfTheCityTheMemberIsIn() throws Exception {
        adjust(home, 1000);
        buyInOther().andExpect(status().isCreated());

        send(get("/api/me"), memberSession)
                .andExpect(jsonPath("$.balanceCents").value(1000))
                .andExpect(jsonPath("$.balances.length()").value(2))
                .andExpect(jsonPath("$.balances[0].cityName").value(home.getName()))
                .andExpect(jsonPath("$.balances[0].balanceCents").value(1000))
                .andExpect(jsonPath("$.balances[1].cityId").value(other.getId()))
                .andExpect(jsonPath("$.balances[1].balanceCents").value(-400));
        send(get("/api/me").cookie(tabletIn(other)), memberSession).andExpect(jsonPath("$.balanceCents").value(-400));
    }

    @Test
    void me_withoutLedgerRows_showsZeroForTheHomeAndTheTabletsCity() throws Exception {
        send(get("/api/me"), memberSession)
                .andExpect(jsonPath("$.balanceCents").value(0))
                .andExpect(jsonPath("$.balances.length()").value(1));
        send(get("/api/me").cookie(tabletIn(other)), memberSession)
                .andExpect(jsonPath("$.balances[0].cityId").value(home.getId()))
                .andExpect(jsonPath("$.balances[1].cityId").value(other.getId()))
                .andExpect(jsonPath("$.balances[1].balanceCents").value(0));
    }

    // ---- payments ----

    @Test
    void confirmedPayment_goesToTheBalanceOfTheCityItWasPaidTo() throws Exception {
        buyInOther().andExpect(status().isCreated());
        long paymentId = reportPayment(in(other, post("/api/payments")));

        send(post("/api/admin/payments/" + paymentId + "/confirm"), adminSession).andExpect(status().isOk());

        assertThat(balanceIn(other)).isEqualTo(800);
        assertThat(balanceIn(home)).isZero();
        send(get("/api/me/payments").param("status", "CONFIRMED"), memberSession)
                .andExpect(jsonPath("$[0].cityName").value(other.getName()));
    }

    @Test
    void enteredPayment_goesToTheAdminsCity() throws Exception {
        sendJson(in(other, post("/api/admin/payments")), adminSession,
                "{\"memberId\":" + member.getId() + ",\"amountCents\":1500}").andExpect(status().isCreated());

        assertThat(balanceIn(other)).isEqualTo(1500);
        assertThat(balanceIn(home)).isZero();
    }

    @Test
    void paymentDetails_showTheChosenCitysIban_alsoOnAnotherCitysTablet() throws Exception {
        send(in(other, get("/api/payments/details")), memberSession)
                .andExpect(jsonPath("$.iban").value(OTHER_IBAN))
                .andExpect(jsonPath("$.cityId").value(other.getId()))
                .andExpect(jsonPath("$.cityName").value(other.getName()));
        send(in(home, get("/api/payments/details")).cookie(tabletIn(other)), memberSession)
                .andExpect(jsonPath("$.iban").value(HOME_IBAN));
    }

    @Test
    void inactiveCity_canBePaidOnlyWhileTheMemberHasABalanceThere() throws Exception {
        entityManager.find(City.class, other.getId()).setActive(false);
        forget();

        send(in(other, get("/api/payments/details")), memberSession)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(164));

        adjust(other, -1200);
        send(in(other, get("/api/payments/details")), memberSession).andExpect(jsonPath("$.iban").value(OTHER_IBAN));
        reportPayment(in(other, post("/api/payments")));
    }

    // ---- fees ----

    @Test
    void monthlyFeeAndItsWaiver_stayInTheCityItWasChargedIn() throws Exception {
        YearMonth month = YearMonth.now(clock).plusMonths(1);
        saveFee(home, month, 700);
        membershipChargeService.chargeMember(member.getId(), month);
        assertThat(balanceIn(home)).isEqualTo(-700);

        moveMemberTo(other);
        Long chargeId = entityManager.createQuery("select c.id from MembershipCharge c where c.member.id = :id", Long.class)
                .setParameter("id", member.getId()).getSingleResult();
        sendJson(post("/api/admin/fees/charges/" + chargeId + "/waive"), adminSession, "{\"note\":\"kolis\"}")
                .andExpect(status().isOk());

        assertThat(balanceIn(home)).isZero();
        assertThat(balanceIn(other)).isZero();
    }

    @Test
    void eventFee_goesToTheEventsCity_andComesBackThere() throws Exception {
        String json = bodyOf(sendJson(in(other, post("/api/admin/events")), adminSession,
                "{\"name\":\"Pidu\",\"startsAt\":\"" + OffsetDateTime.now(clock).plusDays(1) + "\"}").andExpect(status().isCreated()));
        String event = "/api/admin/events/" + JsonPath.read(json, "$.eventId");
        sendJson(put(event + "/fees"), adminSession, "{\"periods\":[{\"validFrom\":null,\"fees\":[{\"levelId\":"
                + member.getLevel().getId() + ",\"amountCents\":1500}]}],\"version\":0}").andExpect(status().isOk());
        send(post(event + "/publish"), adminSession).andExpect(status().isOk());
        sendJson(post(event + "/participants"), adminSession, "{\"memberIds\":[" + member.getId() + "]}").andExpect(status().isOk());

        send(post(event + "/charge"), adminSession).andExpect(status().isOk());
        assertThat(balanceIn(other)).isEqualTo(-1500);
        assertThat(balanceIn(home)).isZero();

        send(delete(event + "/participants/" + member.getId()), adminSession).andExpect(status().isOk());
        assertThat(balanceIn(other)).isZero();
        assertThat(balanceIn(home)).isZero();
    }

    // ---- admin pages ----

    @Test
    void adjustment_changesTheChosenCityAndIsLoggedThere() throws Exception {
        adjust(home, 500);

        adjust(other, -1200).andExpect(jsonPath("$.balanceCents").value(-1200));

        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
        assertThat(balanceIn(home)).isEqualTo(500);
    }

    @Test
    void memberListAndSavedMember_showTheChosenCitysBalance() throws Exception {
        adjust(home, 500);
        adjust(other, -1200);
        String balance = "$[?(@.memberId == " + member.getId() + ")].balanceCents";

        send(in(other, get("/api/admin/members")), adminSession).andExpect(jsonPath(balance).value(-1200));
        send(in(home, get("/api/admin/members")), adminSession).andExpect(jsonPath(balance).value(500));
        Member saved = entityManager.find(Member.class, member.getId());
        sendJson(in(other, put("/api/admin/members/" + member.getId())), adminSession, "{\"email\":\"" + saved.getEmail()
                + "\",\"displayName\":\"Uus Nimi\",\"role\":\"MEMBER\",\"active\":true,\"feeExempt\":false,\"levelId\":"
                + saved.getLevel().getId() + ",\"version\":" + saved.getVersion() + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.balanceCents").value(-1200));
    }

    @Test
    void dashboardDebts_areThatCitysOnly() throws Exception {
        adjust(home, 5000);
        adjust(other, -1200);

        send(in(other, get("/api/admin/dashboard")), adminSession)
                .andExpect(jsonPath("$.openDebtCents").value(1200))
                .andExpect(jsonPath("$.debtorCount").value(1))
                .andExpect(jsonPath("$.largestDebts[0].owedCents").value(1200));
        List<Integer> homeDebtors = JsonPath.read(bodyOf(send(in(home, get("/api/admin/dashboard")), adminSession)),
                "$.largestDebts[*].memberId");
        assertThat(homeDebtors).doesNotContain(Math.toIntExact(member.getId()));
    }

    @Test
    void invoice_asksForTheDebtInItsCity_whateverTheHomeCityAndItsPrepayment() throws Exception {
        adjust(home, 5000, "Kodulinna ettemaks");
        adjust(other, -1200, "Teise linna võlg");

        send(in(other, get("/api/admin/invoices/candidates")), adminSession)
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].balanceCents").value(-1200));
        String request = "{\"memberIds\":[" + member.getId() + "]}";
        sendJson(in(home, post("/api/admin/invoices")), adminSession, request)
                .andExpect(jsonPath("$[0].skipReason").value("NOT_IN_DEBT"));
        sendJson(in(other, post("/api/admin/invoices")), adminSession, request)
                .andExpect(jsonPath("$[0].status").value("SENT")).andExpect(jsonPath("$[0].invoice.amountCents").value(1200));

        assertThat(fakeMailer.last().body()).contains("Teise linna võlg").doesNotContain("Kodulinna ettemaks");
        assertThat(fakeMailer.last().body().replaceAll("[ \\u00A0]", "")).contains(OTHER_IBAN).doesNotContain(HOME_IBAN);
    }

    // ---- history ----

    @Test
    void entries_carryTheirCity_andCanBeLimitedToOne() throws Exception {
        adjust(home, 500);
        adjust(other, -1200);

        send(get("/api/me/entries"), memberSession).andExpect(jsonPath("$.entries.length()").value(2));
        send(in(other, get("/api/me/entries")), memberSession)
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].amountCents").value(-1200))
                .andExpect(jsonPath("$.entries[0].cityId").value(other.getId()))
                .andExpect(jsonPath("$.entries[0].cityName").value(other.getName()));
    }

    // ---- unknown city ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/payments/details", "/api/me/entries"})
    void memberPages_unknownCity_return404(String path) throws Exception {
        send(get(path).param("cityId", UNKNOWN_CITY), memberSession)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value(101));
    }

    @Test
    void reportAndAdminMemberRequests_unknownCity_return404() throws Exception {
        sendJson(post("/api/payments").param("cityId", UNKNOWN_CITY), memberSession, "{\"amountCents\":1200}")
                .andExpect(status().isNotFound());
        send(get("/api/admin/members").param("cityId", UNKNOWN_CITY), adminSession).andExpect(status().isNotFound());
        sendJson(post("/api/admin/members/" + member.getId() + "/adjustments").param("cityId", UNKNOWN_CITY), adminSession,
                "{\"amountCents\":1,\"note\":\"x\"}").andExpect(status().isNotFound());
    }

    // ---- helpers ----

    // Through the API, so the city gets everything a new city gets
    private City createCityAsAdmin() throws Exception {
        String json = bodyOf(sendJson(post("/api/admin/cities"), adminSession,
                "{\"name\":\"Tartu " + UUID.randomUUID() + "\"}").andExpect(status().isCreated()));
        return entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
    }

    private ResultActions buyInOther() throws Exception {
        return sendJson(in(other, post("/api/purchases")), memberSession, "{\"requestId\":\"" + UUID.randomUUID()
                + "\",\"expectedTotalCents\":400,\"lines\":[{\"productId\":" + otherBeer.getId() + ",\"quantity\":1}]}");
    }

    private ResultActions adjust(City city, long amountCents) throws Exception {
        return adjust(city, amountCents, "Test");
    }

    private ResultActions adjust(City city, long amountCents, String note) throws Exception {
        return sendJson(in(city, post("/api/admin/members/" + member.getId() + "/adjustments")), adminSession,
                "{\"amountCents\":" + amountCents + ",\"note\":\"" + note + "\"}").andExpect(status().isCreated());
    }

    private long balanceIn(City city) {
        entityManager.flush();
        return entityManager.createQuery("select coalesce(sum(b.balanceCents), 0) from MemberBalance b "
                        + "where b.id.memberId = :memberId and b.id.cityId = :cityId", Long.class)
                .setParameter("memberId", member.getId()).setParameter("cityId", city.getId()).getSingleResult();
    }

    private void saveFee(City city, YearMonth month, long amountCents) throws Exception {
        sendJson(in(city, post("/api/admin/fees")), adminSession, "{\"validFrom\":\"" + month + "\",\"fees\":[{\"levelId\":"
                + member.getLevel().getId() + ",\"amountCents\":" + amountCents + "}]}").andExpect(status().isOk());
    }

    private Long onlyPurchaseId() {
        return entityManager.createQuery("select p.id from Purchase p where p.member.id = :id", Long.class)
                .setParameter("id", member.getId()).getSingleResult();
    }

    private long reportPayment(MockHttpServletRequestBuilder request) throws Exception {
        String json = bodyOf(sendJson(request, memberSession, "{\"amountCents\":1200}").andExpect(status().isCreated()));
        return ((Number) JsonPath.read(json, "$.paymentId")).longValue();
    }

    private void setIban(City city, String iban) {
        entityManager.createQuery("update Organisation o set o.name = 'Ühing', o.iban = :iban where o.city.id = :id")
                .setParameter("iban", iban).setParameter("id", city.getId()).executeUpdate();
        forget();
    }

    private void moveMemberTo(City city) {
        entityManager.find(Member.class, member.getId()).setHomeCity(entityManager.find(City.class, city.getId()));
        forget();
    }

    private Cookie tabletIn(City city) {
        String deviceToken = "money-tablet-" + UUID.randomUUID();
        testData.trustedDevice("Linna tahvel", deviceService.hash(deviceToken), entityManager.find(Member.class, admin.getId()),
                entityManager.find(City.class, city.getId()));
        forget();
        return new Cookie(DeviceService.DEVICE_COOKIE_NAME, deviceToken);
    }

    private AuditLog lastLogEntry() {
        return entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(1).getSingleResult();
    }

    private static MockHttpServletRequestBuilder in(City city, MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(session));
        forget();
        return result;
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body), session);
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
