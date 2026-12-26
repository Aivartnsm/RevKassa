package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.valvelevel.ValveLevel;
import ee.revkassa.service.StockMove;
import ee.revkassa.service.StockService;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B52c: every city has its own cash box, payments, valve reports and levels that keep watch. Nothing done in one city
 * shows or counts in another. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class CityMoneyFlowTest {

    private static final int START_STOCK = 20;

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
    private EntityManager entityManager;

    private Member admin;
    private Member member;
    private MockHttpSession adminSession;
    private MockHttpSession memberSession;
    private City home;
    private City other;
    private Product otherBeer;

    // The member lives in the home city; the other city is new, so its box, payments and valve start empty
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
        forget();
    }

    // ---- cash box ----

    @Test
    void cashMovement_changesOnlyThatCitysBoxAndIsLoggedThere() throws Exception {
        long homeBox = boxOf(home);

        moveCash(other, "DEPOSIT", 2000).andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceCents").value(2000))
                .andExpect(jsonPath("$.movements.length()").value(1));

        assertThat(boxOf(other)).isEqualTo(2000);
        assertThat(boxOf(home)).isEqualTo(homeBox);
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @Test
    void withdrawal_cannotUseAnotherCitysMoney() throws Exception {
        moveCash(home, "DEPOSIT", 5000).andExpect(status().isOk());
        moveCash(other, "DEPOSIT", 1000).andExpect(status().isOk());

        moveCash(other, "WITHDRAWAL", 1001)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(160));

        assertThat(boxOf(other)).isEqualTo(1000);
    }

    @Test
    void count_isComparedWithThatCitysBox() throws Exception {
        moveCash(home, "DEPOSIT", 5000).andExpect(status().isOk());

        moveCash(other, "COUNT", 700).andExpect(status().isOk())
                .andExpect(jsonPath("$.movements[0].amountCents").value(700))
                .andExpect(jsonPath("$.balanceCents").value(700));
    }

    @Test
    void cashPurchaseAndItsUndo_moveTheBoxOfThePurchasesCity() throws Exception {
        long homeBox = boxOf(home);

        buyWithCash().andExpect(status().isCreated());
        assertThat(boxOf(other)).isEqualTo(400);
        assertThat(boxOf(home)).isEqualTo(homeBox);

        // Undone without naming the city, as from the home city
        send(post("/api/purchases/" + onlyPurchaseId() + "/undo"), memberSession).andExpect(status().isOk());
        assertThat(boxOf(other)).isZero();
        assertThat(boxOf(home)).isEqualTo(homeBox);
    }

    // ---- payments ----

    @Test
    void reportedPayment_isInTheHomeCitysQueueOnly() throws Exception {
        long paymentId = reportPayment(post("/api/payments"));

        assertThat(paymentIdsIn(home, "PENDING")).contains(paymentId);
        assertThat(paymentIdsIn(other, "PENDING")).isEmpty();
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(home.getId());
    }

    @Test
    void reportedPayment_goesToTheCityWhoseIbanTheMemberSees_onATabletTheTabletsCity() throws Exception {
        setIban(home, "EE471000001020145685");
        setIban(other, "EE382200221020145685");
        Cookie tablet = tabletIn(other);

        send(get("/api/payments/details").cookie(tablet), memberSession)
                .andExpect(jsonPath("$.iban").value("EE382200221020145685"));
        long paymentId = reportPayment(post("/api/payments").cookie(tablet));

        assertThat(paymentIdsIn(other, "PENDING")).containsExactly(paymentId);
    }

    @Test
    void reportedPayment_followsTheMembersHomeCity() throws Exception {
        moveMemberTo(other);

        long paymentId = reportPayment(post("/api/payments"));

        assertThat(paymentIdsIn(other, "PENDING")).containsExactly(paymentId);
        assertThat(paymentIdsIn(home, "PENDING")).doesNotContain(paymentId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirm|CONFIRMED", "reject|REJECTED"})
    void decidedPayment_keepsItsCity_evenIfTheMemberHasMoved(String actionAndStatus) throws Exception {
        String[] parts = actionAndStatus.split("\\|");
        long paymentId = reportPayment(post("/api/payments"));
        moveMemberTo(other);

        send(post("/api/admin/payments/" + paymentId + "/" + parts[0]), adminSession).andExpect(status().isOk());

        assertThat(lastLogEntry().getCity().getId()).isEqualTo(home.getId());
        assertThat(paymentIdsIn(home, parts[1])).contains(paymentId);
        assertThat(paymentIdsIn(other, parts[1])).isEmpty();
    }

    @Test
    void enteredPayment_isInTheChosenCityWhateverTheMembersHome() throws Exception {
        String json = sendJson(in(other, post("/api/admin/payments")), adminSession,
                "{\"memberId\":" + member.getId() + ",\"amountCents\":1500}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long paymentId = ((Number) JsonPath.read(json, "$.paymentId")).longValue();

        assertThat(paymentIdsIn(other, "CONFIRMED")).containsExactly(paymentId);
        assertThat(paymentIdsIn(home, "CONFIRMED")).doesNotContain(paymentId);
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @Test
    void dashboard_countsOnlyThatCitysPendingPayments() throws Exception {
        reportPayment(post("/api/payments"));

        send(in(other, get("/api/admin/dashboard")), adminSession)
                .andExpect(jsonPath("$.pendingPaymentCount").value(0))
                .andExpect(jsonPath("$.pendingPaymentCents").value(0));

        moveMemberTo(other);
        reportPayment(post("/api/payments"));
        send(in(other, get("/api/admin/dashboard")), adminSession)
                .andExpect(jsonPath("$.pendingPaymentCount").value(1))
                .andExpect(jsonPath("$.pendingPaymentCents").value(1200));
    }

    // ---- keeping watch ----

    @Test
    void newCity_onlyAdminsKeepWatch() throws Exception {
        allowWatchIn(home);

        send(in(other, get("/api/valve")), memberSession)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(161));
        send(in(other, get("/api/valve")), adminSession).andExpect(status().isOk());
    }

    @Test
    void savingLevels_changesOnlyThatCityAndIsLoggedThere() throws Exception {
        allowWatchIn(home);
        String levelPath = "$[?(@.levelId == " + member.getLevel().getId() + ")].allowed";

        saveLevels(other, List.of(member.getLevel().getId())).andExpect(status().isOk())
                .andExpect(jsonPath(levelPath).value(true));
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());

        saveLevels(home, List.of()).andExpect(status().isOk());
        send(in(home, get("/api/admin/valve/levels")), adminSession).andExpect(jsonPath(levelPath).value(false));
        send(in(other, get("/api/admin/valve/levels")), adminSession).andExpect(jsonPath(levelPath).value(true));
        send(in(home, get("/api/valve")), memberSession).andExpect(status().isForbidden());
        send(in(other, get("/api/valve")), memberSession).andExpect(status().isOk());
    }

    @Test
    void valveAllowed_isOfTheTabletsCity_elsewhereOfTheHomeCity() throws Exception {
        forbidWatchIn(home);
        allowWatchIn(other);

        send(get("/api/me"), memberSession).andExpect(jsonPath("$.valveAllowed").value(false));
        send(get("/api/me").cookie(tabletIn(other)), memberSession).andExpect(jsonPath("$.valveAllowed").value(true));
    }

    @Test
    void watchSession_needsTheRightInTheTabletsCity() throws Exception {
        allowWatchIn(home);
        forbidWatchIn(other);

        send(post("/api/valve/session").cookie(tabletIn(other)), memberSession)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(161));
        send(post("/api/valve/session").cookie(tabletIn(home)), memberSession).andExpect(status().isNoContent());
    }

    @Test
    void valveReport_countsTheCitysBoxAndShowsOnlyThere() throws Exception {
        moveCash(other, "DEPOSIT", 1000).andExpect(status().isOk());
        long homeBox = boxOf(home);

        sendJson(post("/api/valve/reports").cookie(tabletIn(other)), adminSession,
                "{\"note\":\"Teise linna valve\",\"cashCountedCents\":900}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cashBalanceCents").value(900))
                .andExpect(jsonPath("$.recentReports.length()").value(1))
                .andExpect(jsonPath("$.recentReports[0].cashDifferenceCents").value(-100));

        assertThat(boxOf(other)).isEqualTo(900);
        assertThat(boxOf(home)).isEqualTo(homeBox);
        assertThat(reportNotesIn(other)).containsExactly("Teise linna valve");
        assertThat(reportNotesIn(home)).doesNotContain("Teise linna valve");
        List<String> homePageNotes = JsonPath.read(bodyOf(send(in(home, get("/api/valve")), adminSession)),
                "$.recentReports[*].note");
        assertThat(homePageNotes).doesNotContain("Teise linna valve");
    }

    // ---- unknown city ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/admin/cash", "/api/admin/payments", "/api/admin/valve/levels", "/api/admin/valve/reports"})
    void adminPages_unknownCity_return404(String path) throws Exception {
        send(get(path).param("cityId", String.valueOf(Long.MAX_VALUE)), adminSession)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST|/api/admin/cash/movements|{\"action\":\"DEPOSIT\",\"amountCents\":1,\"note\":\"x\"}",
            "POST|/api/admin/payments|{\"memberId\":MEMBER,\"amountCents\":1}",
            "PUT|/api/admin/valve/levels|{\"levelIds\":[]}"})
    void adminChanges_unknownCity_return404(String request) throws Exception {
        String[] parts = request.split("\\|");
        MockHttpServletRequestBuilder builder = parts[0].equals("PUT") ? put(parts[1]) : post(parts[1]);

        sendJson(builder.param("cityId", String.valueOf(Long.MAX_VALUE)), adminSession,
                parts[2].replace("MEMBER", member.getId().toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));
    }

    // ---- helpers ----

    // Through the API, so the city gets everything a new city gets
    private City createCityAsAdmin() throws Exception {
        String json = bodyOf(sendJson(post("/api/admin/cities"), adminSession,
                "{\"name\":\"Tartu " + UUID.randomUUID() + "\"}").andExpect(status().isCreated()));
        return entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
    }

    private ResultActions moveCash(City city, String action, long amountCents) throws Exception {
        return sendJson(in(city, post("/api/admin/cash/movements")), adminSession,
                "{\"action\":\"" + action + "\",\"amountCents\":" + amountCents + ",\"note\":\"Test\"}");
    }

    private long boxOf(City city) throws Exception {
        String json = bodyOf(send(in(city, get("/api/admin/cash")), adminSession).andExpect(status().isOk()));
        return ((Number) JsonPath.read(json, "$.balanceCents")).longValue();
    }

    private ResultActions buyWithCash() throws Exception {
        return sendJson(in(other, post("/api/purchases")), memberSession, "{\"requestId\":\"" + UUID.randomUUID()
                + "\",\"expectedTotalCents\":400,\"paymentMethod\":\"CASH\",\"lines\":[{\"productId\":"
                + otherBeer.getId() + ",\"quantity\":1}]}");
    }

    private Long onlyPurchaseId() {
        return entityManager.createQuery("select p.id from Purchase p where p.member.id = :id", Long.class)
                .setParameter("id", member.getId()).getSingleResult();
    }

    private long reportPayment(MockHttpServletRequestBuilder request) throws Exception {
        String json = bodyOf(sendJson(request, memberSession, "{\"amountCents\":1200}").andExpect(status().isCreated()));
        return ((Number) JsonPath.read(json, "$.paymentId")).longValue();
    }

    private List<Long> paymentIdsIn(City city, String status) throws Exception {
        String json = bodyOf(send(in(city, get("/api/admin/payments").param("status", status)), adminSession)
                .andExpect(status().isOk()));
        List<Number> ids = JsonPath.read(json, "$[*].paymentId");
        return ids.stream().map(Number::longValue).toList();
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

    private ResultActions saveLevels(City city, List<Long> levelIds) throws Exception {
        return sendJson(in(city, put("/api/admin/valve/levels")), adminSession, "{\"levelIds\":" + levelIds + "}");
    }

    private void allowWatchIn(City city) {
        forbidWatchIn(city);
        entityManager.persist(new ValveLevel(city.getId(), member.getLevel().getId()));
        forget();
    }

    private void forbidWatchIn(City city) {
        entityManager.createQuery("delete from ValveLevel v where v.id.cityId = :id")
                .setParameter("id", city.getId()).executeUpdate();
        forget();
    }

    private List<String> reportNotesIn(City city) throws Exception {
        return JsonPath.read(bodyOf(send(in(city, get("/api/admin/valve/reports")), adminSession)
                .andExpect(status().isOk())), "$.reports[*].note");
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
