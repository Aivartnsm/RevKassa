package ee.revkassa.controller.admin.income;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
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

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B60: the monthly report (docs/LAEKURI-TABEL.md 6): the month and source of settled claims, the bar, totals and rights.
 * The cities are new, so nothing else is in their numbers. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminMonthlyIncomeFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private AccountService accountService;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;
    private City city;
    private City other;

    @BeforeEach
    void createCities() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        city = testData.city("Linn " + UUID.randomUUID(), true);
        other = testData.city("Teine " + UUID.randomUUID(), true);
        forget();
    }

    @AfterEach
    void balancesMatchClaimsAndReceipts() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    // ---- settled claims ----

    @Test
    void claim_countsWholeInTheMonthItWasFullySettled() throws Exception {
        Member anna = member("Anna");
        claim(anna, city, 1000, "Rent", "2026-01-10");
        receive(anna, city, 400, "Swed Tartu", "2026-02-05");
        receive(anna, city, 600, "Swed Tallinn", "2026-03-05");

        send(income(city, "2026-02"), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.settledCents").value(0))
                .andExpect(jsonPath("$.totals.receivedCents").value(400))
                .andExpect(jsonPath("$.totals.differenceCents").value(400))
                .andExpect(jsonPath("$.claims").isEmpty());
        // Without a month: the newest one with something settled
        send(income(city, null), adminSession)
                .andExpect(jsonPath("$.month").value("2026-03"))
                .andExpect(jsonPath("$.months.length()").value(1))
                .andExpect(jsonPath("$.totals.settledCents").value(1000))
                .andExpect(jsonPath("$.totals.receivedCents").value(600))
                .andExpect(jsonPath("$.totals.differenceCents").value(-400))
                .andExpect(jsonPath("$.totals.settledCount").value(1))
                .andExpect(jsonPath("$.claims[0].description").value("Rent"))
                .andExpect(jsonPath("$.claims[0].claimMonth").value("2026-01"))
                .andExpect(jsonPath("$.claims[0].claimDate").value("2026-01-10"))
                .andExpect(jsonPath("$.claims[0].settledOn").value("2026-03-05"))
                .andExpect(jsonPath("$.claims[0].memberName").value("Anna"))
                .andExpect(jsonPath("$.claims[0].source").value("Swed Tallinn"));
    }

    @Test
    void prepayment_settlesALaterClaimInTheClaimsOwnMonth() throws Exception {
        Member anna = member("Anna");
        receive(anna, city, 1000, "Swed Tartu", "2026-01-05");
        claim(anna, city, 1000, "Rent", "2026-03-10");

        send(income(city, "2026-03"), adminSession)
                .andExpect(jsonPath("$.totals.settledCents").value(1000))
                .andExpect(jsonPath("$.totals.receivedCents").value(0))
                .andExpect(jsonPath("$.claims[0].sourceGroup").value("SWED_TARTU"));
        assertThat(this.<String>read(income(city, null), "$.months")).containsExactly("2026-03");
    }

    @Test
    void zeroClaims_count_andUnknownPayersAreReceived_andResignedMembersCount() throws Exception {
        Member anna = member("Anna");
        claim(anna, city, 0, "Rent (30 klubi)", "2026-03-01");
        change(anna, member -> member.setResigned(true));
        receive(null, city, 700, "Swed Tartu", "2026-03-05");

        send(income(city, "2026-03"), adminSession)
                .andExpect(jsonPath("$.totals.settledCount").value(1))
                .andExpect(jsonPath("$.totals.settledCents").value(0))
                .andExpect(jsonPath("$.totals.receivedCents").value(700))
                .andExpect(jsonPath("$.claimNames[0].share").value(0.0));
    }

    // ---- sources ----

    @Test
    void source_isOfTheLastReceiptInOrderUpToTheSettlingDay() throws Exception {
        Member anna = member("Anna");
        receive(anna, city, 1000, "Swed Tallinn", "2026-03-04");
        // Entered later with an earlier date: the last in order
        receive(anna, city, 100, "Kuluaruanne Tartu", "2026-03-02");
        // After the claim was settled
        receive(anna, city, 100, "Sularaha", "2026-03-20");
        claim(anna, city, 1000, "Rent", "2026-03-05");
        claim(member("Boris"), city, 0, "Null", "2026-03-05");
        Member carl = member("Carl");
        receive(carl, city, 50, null, "2026-03-01");
        claim(carl, city, 50, "Allikata", "2026-03-05");

        assertThat(this.<String>read(income(city, "2026-03"), "$.claims[*].sourceGroup")).containsExactly("OTHER", "OTHER", "SWED_TARTU");
        assertThat(this.<String>read(income(city, "2026-03").param("source", "SWED_TARTU"), "$.claims[*].source")).containsExactly("Kuluaruanne Tartu");
    }

    @Test
    void chosenSource_narrowsTheNumbers_butNotTheComparisonOrRecentMonths() throws Exception {
        Member anna = member("Anna");
        claim(anna, city, 300, "Rent", "2026-03-01");
        claim(anna, city, 100, "Trahv", "2026-03-01");
        receive(anna, city, 400, "Kuluaruanne Tartu", "2026-03-05");
        Member boris = member("Boris");
        claim(boris, city, 500, "Rent", "2026-03-01");
        receive(boris, city, 600, "Swed Tallinn", "2026-03-06");
        receive(boris, city, 50, "Sularaha", "2026-03-07");

        send(income(city, "2026-03").param("source", "SWED_TARTU"), adminSession)
                .andExpect(jsonPath("$.source").value("SWED_TARTU"))
                .andExpect(jsonPath("$.totals.settledCents").value(400))
                .andExpect(jsonPath("$.totals.receivedCents").value(400))
                .andExpect(jsonPath("$.totals.settledCount").value(2))
                .andExpect(jsonPath("$.claimNames[0].description").value("Rent"))
                .andExpect(jsonPath("$.claimNames[0].share").value(0.75))
                .andExpect(jsonPath("$.claimNames[1].share").value(0.25))
                .andExpect(jsonPath("$.sources.length()").value(3))
                .andExpect(jsonPath("$.sources[0].totals.settledCents").value(400))
                .andExpect(jsonPath("$.sources[1].source").value("SWED_TALLINN"))
                .andExpect(jsonPath("$.sources[1].totals.settledCents").value(500))
                .andExpect(jsonPath("$.sources[1].totals.receivedCents").value(600))
                .andExpect(jsonPath("$.sources[2].totals.receivedCents").value(50))
                .andExpect(jsonPath("$.recentMonths[0].totals.settledCents").value(900))
                .andExpect(jsonPath("$.recentMonths[0].totals.receivedCents").value(1050));
        send(income(city, "2026-03"), adminSession)
                .andExpect(jsonPath("$.claimNames[0].settledCents").value(800))
                .andExpect(jsonPath("$.claimNames[0].settledCount").value(2));
    }

    @Test
    void recentMonths_areTheNewestTwenty_whateverMonthIsChosen() throws Exception {
        Member anna = member("Anna");
        for (int i = 0; i < 22; i++) {
            claim(anna, city, 0, "Null", "%d-%02d-01".formatted(2024 + i / 12, i % 12 + 1));
        }

        List<String> recent = read(income(city, "2024-01"), "$.recentMonths[*].month");
        assertThat(recent).hasSize(20).startsWith("2025-10", "2025-09").endsWith("2024-03");
        assertThat(this.<String>read(income(city, "2024-01"), "$.months")).hasSize(22);
    }

    // ---- bar ----

    @Test
    void paidBar_isOneRowForAMonthsPurchasesSettledOnTheSameDay() throws Exception {
        Member anna = member("Anna");
        buy(anna, city, 100, PaymentMethodEnum.BALANCE, "2026-02-10T12:00:00Z");
        buy(anna, city, 200, PaymentMethodEnum.BALANCE, "2026-02-20T12:00:00Z");
        // Still February in UTC, already March in Tallinn
        buy(anna, city, 400, PaymentMethodEnum.BALANCE, "2026-02-28T22:30:00Z");
        buy(anna, city, 800, PaymentMethodEnum.BALANCE, "2026-03-02T12:00:00Z");
        receive(anna, city, 700, "Swed Tartu", "2026-03-05");

        send(income(city, "2026-03"), adminSession)
                .andExpect(jsonPath("$.totals.settledCents").value(700))
                .andExpect(jsonPath("$.totals.settledCount").value(2))
                .andExpect(jsonPath("$.claimNames.length()").value(1))
                .andExpect(jsonPath("$.claimNames[0].description").value("Baar"))
                .andExpect(jsonPath("$.claims[0].claimId").isEmpty())
                .andExpect(jsonPath("$.claims[0].claimMonth").value("2026-02"))
                .andExpect(jsonPath("$.claims[0].amountCents").value(300))
                .andExpect(jsonPath("$.claims[1].claimMonth").value("2026-03"))
                .andExpect(jsonPath("$.claims[1].amountCents").value(400));
    }

    @Test
    void withoutBar_moneyThatPaidForTheBarSettlesTheClaim() throws Exception {
        Member anna = member("Anna");
        buy(anna, city, 500, PaymentMethodEnum.BALANCE, "2026-02-10T12:00:00Z");
        claim(anna, city, 500, "Rent", "2026-02-15");
        receive(anna, city, 500, "Swed Tartu", "2026-03-05");

        assertThat(this.<String>read(income(city, "2026-03"), "$.claims[*].description")).containsExactly("Baar");
        assertThat(this.<String>read(income(city, "2026-03").param("withoutBar", "true"), "$.claims[*].description")).containsExactly("Rent");
    }

    @Test
    void cashSales_areApartFromEverything() throws Exception {
        Member anna = member("Anna");
        // Already March in Tallinn
        buy(anna, city, 300, PaymentMethodEnum.CASH, "2026-02-28T22:30:00Z");
        // Already April in Tallinn
        buy(anna, city, 1000, PaymentMethodEnum.CASH, "2026-03-31T21:30:00Z");
        buy(anna, other, 5000, PaymentMethodEnum.CASH, "2026-03-10T12:00:00Z");
        buy(anna, city, 70, PaymentMethodEnum.CASH, "2026-03-10T12:00:00Z").setStatus(PurchaseStatusEnum.REVERSED);
        forget();

        send(income(city, "2026-03").param("source", "SWED_TALLINN"), adminSession)
                .andExpect(jsonPath("$.barCashCents").value(300))
                .andExpect(jsonPath("$.totals.settledCents").value(0))
                .andExpect(jsonPath("$.totals.receivedCents").value(0))
                .andExpect(jsonPath("$.months").isEmpty());
    }

    // ---- cities, requests and rights ----

    @Test
    void cities_doNotMix_andWithoutCityAllAreCounted() throws Exception {
        Member anna = member("Anna");
        String name = "Rent " + UUID.randomUUID();
        claim(anna, city, 100, name, "2026-03-01");
        receive(anna, city, 100, "Swed Tartu", "2026-03-02");
        claim(anna, other, 200, name, "2026-03-01");
        receive(anna, other, 200, "Swed Tallinn", "2026-03-03");

        assertThat(this.<Integer>read(income(city, "2026-03"), "$.claims[*].amountCents")).containsExactly(100);
        assertThat(this.<String>read(income(city, "2026-03"), "$.claims[*].source")).containsExactly("Swed Tartu");
        assertThat(this.<Integer>read(get("/api/admin/monthly-income").param("month", "2026-03"),
                "$.claimNames[?(@.description == '" + name + "')].settledCents")).containsExactly(300);
    }

    @Test
    void emptyCity_showsThisMonthWithZeros_andBadParametersAreRefused() throws Exception {
        send(income(city, null), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.month").isNotEmpty())
                .andExpect(jsonPath("$.totals.settledCount").value(0));
        assertError(send(income(city, "2026-13"), adminSession), 400, 104);
        assertError(send(income(city, null).param("source", "SEB"), adminSession), 400, 104);
        assertError(send(get("/api/admin/monthly-income").param("cityId", "0"), adminSession), 404, 101);
    }

    @Test
    void oneCitysTreasurer_seesOnlyThatCity() throws Exception {
        MockHttpSession session = treasurerSession(city, PermissionLevelEnum.VIEW);

        send(income(city, null), session).andExpect(status().isOk());
        assertError(send(income(other, null), session), 403, 167);
        assertError(send(get("/api/admin/monthly-income"), session), 403, 167);
        send(get("/api/admin/monthly-income"), treasurerSession(null, PermissionLevelEnum.VIEW)).andExpect(status().isOk());
    }

    // ---- requests ----

    // month null = left out
    private static MockHttpServletRequestBuilder income(City city, String month) {
        MockHttpServletRequestBuilder request = in(city, get("/api/admin/monthly-income"));
        return month == null ? request : request.param("month", month);
    }

    private <T> List<T> read(MockHttpServletRequestBuilder request, String path) throws Exception {
        return JsonPath.read(bodyOf(send(request, adminSession)), path);
    }

    private void claim(Member of, City city, long amountCents, String description, String date) throws Exception {
        bodyOf(sendJson(in(city, post("/api/admin/claims")), adminSession, "{\"claims\":[{\"memberId\":" + of.getId() + ",\"amountCents\":"
                + amountCents + ",\"description\":\"" + description + "\",\"claimDate\":\"" + date + "\"}]}"));
    }

    // from null = unknown payer
    private void receive(Member from, City city, long amountCents, String source, String date) throws Exception {
        bodyOf(sendJson(in(city, post("/api/admin/receipts")), adminSession, "{\"receipts\":[{\"memberId\":" + (from == null ? null : from.getId())
                + ",\"amountCents\":" + amountCents + ",\"source\":" + (source == null ? null : "\"" + source + "\"")
                + ",\"receiptDate\":\"" + date + "\"}]}"));
    }

    private Purchase buy(Member buyer, City city, long totalCents, PaymentMethodEnum paymentMethod, String time) {
        Member member = entityManager.find(Member.class, buyer.getId());
        Purchase purchase = new Purchase();
        purchase.setMember(member);
        purchase.setCity(entityManager.find(City.class, city.getId()));
        purchase.setTotalCents(totalCents);
        purchase.setStatus(PurchaseStatusEnum.COMPLETED);
        purchase.setPaymentMethod(paymentMethod);
        purchase.setCreatedAt(OffsetDateTime.parse(time));
        entityManager.persist(purchase);
        if (paymentMethod == PaymentMethodEnum.BALANCE) {
            accountService.post(AccountPosting.purchase(member, totalCents, purchase));
        }
        entityManager.flush();
        return purchase;
    }

    // ---- helpers ----

    // Lives in the new city
    private Member member(String name) {
        Member created = testSessions.createMember(MemberRoleEnum.MEMBER);
        change(created, member -> {
            member.setDisplayName(name);
            member.setHomeCity(entityManager.find(City.class, city.getId()));
        });
        return created;
    }

    private void change(Member of, Consumer<Member> change) {
        entityManager.flush();
        change.accept(entityManager.find(Member.class, of.getId()));
        forget();
    }

    // null = a role for every city
    private MockHttpSession treasurerSession(City city, PermissionLevelEnum level) throws Exception {
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        MockHttpSession session = testSessions.passwordSession(treasurer);
        Role role = new Role();
        role.setName("Laekur " + UUID.randomUUID());
        role.setCity(city == null ? null : entityManager.find(City.class, city.getId()));
        role.getPermissions().put(AdminPageEnum.MONTHLY_INCOME, level);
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
