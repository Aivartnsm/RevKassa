package ee.revkassa.controller.admin.receipt;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.hamcrest.Matchers;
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

import java.time.OffsetDateTime;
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
 * B58: the treasurer's receipts and their sources over the API. What is the same as for claims is tested in
 * AdminClaimFlowTest. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminReceiptFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;
    private Member anna;
    private Member boris;
    private City home;
    private City other;

    @BeforeEach
    void createMembersAndCities() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        anna = member("Anna Aas", "Aas, Anna");
        boris = member("Boris Bõõs", null);
        home = admin.getHomeCity();
        other = testData.city("Teine " + UUID.randomUUID(), true);
        forget();
    }

    @AfterEach
    void balancesMatchClaimsAndReceipts() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    // ---- receipts ----

    @Test
    void list_showsWhatIsUsed_andFilters() throws Exception {
        claim(anna, 2500);
        add(receipt(anna, 2000, "2026-03-31", "Swed Tartu"), receipt(anna, 1000, "2026-04-01", "Sularaha"), receipt(anna, 700, "2026-04-02", null));

        send(receiptsOf(anna), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.receipts[*].status").value(Matchers.contains("PREPAYMENT", "PARTLY_USED", "USED")))
                .andExpect(jsonPath("$.receipts[*].unusedCents").value(Matchers.contains(700, 500, 0)))
                .andExpect(jsonPath("$.receipts[0].runningCents").value(3700))
                .andExpect(jsonPath("$.receipts[0].registerName").value("Aas, Anna"));
        assertThat(amounts(receiptsOf(anna).param("month", "2026-03"))).containsExactly(2000);
        assertThat(amounts(receiptsOf(anna).param("status", "PARTLY_USED"))).containsExactly(1000);
        assertThat(amounts(receiptsOf(anna).param("source", "swed tartu"))).containsExactly(2000);
        assertThat(amounts(receiptsOf(anna).param("search", "sula"))).containsExactly(1000);
        for (String sort : List.of("MEMBER", "DESCRIPTION", "SOURCE", "UNUSED", "RECEIPT_DATE", "POSITION")) {
            assertThat(amounts(receiptsOf(anna).param("sort", sort))).hasSize(3);
        }
        assertThat(amounts(receiptsOf(anna).param("sort", "AMOUNT").param("descending", "true"))).containsExactly(2000, 1000, 700);
        assertThat(amounts(receiptsOf(anna).param("sort", "SOURCE"))).containsExactly(1000, 2000, 700);
    }

    @Test
    void unknownPayer_changesNoBalance_untilTheMemberIsChosen() throws Exception {
        long id = add(receipt(null, 1200, "2026-03-01", "SEB")).getFirst();
        add(receipt(anna, 100, "2026-03-01", null));

        String unknown = bodyOf(send(in(home, get("/api/admin/receipts")).param("unknownPayerOnly", "true"), adminSession));
        assertThat(JsonPath.<List<Object>>read(unknown, "$.receipts[?(@.receiptId == " + id + ")].runningCents")).containsOnlyNulls().hasSize(1);
        assertThat(JsonPath.<List<Integer>>read(unknown, "$.receipts[?(@.amountCents == 100 && @.memberId == " + anna.getId() + ")]")).isEmpty();
        assertThat(balance(boris, home)).isZero();

        update(id, receipt(boris, 1200, "2026-03-01", "SEB"), 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.memberName").value("Boris Bõõs")).andExpect(jsonPath("$.runningCents").value(1200));

        assertThat(balance(boris, home)).isEqualTo(1200);
        assertThat(logOf("RECEIPT").getFirst()).startsWith("RECEIPT_ADDED|maksja teadmata|summa 12,00");
        assertThat(logOf("RECEIPT").getLast()).isEqualTo("RECEIPT_UPDATED|Boris Bõõs|liige maksja teadmata → Boris Bõõs");
    }

    @Test
    void delete_opensTheClaimsItCovered_andIsLogged_andAnOldVersionIsRefused() throws Exception {
        claim(anna, 1000);
        long id = add(receipt(anna, 1000, "2026-03-01", null)).getFirst();
        update(id, receipt(anna, 900, "2026-03-01", null), 0).andExpect(status().isOk());

        assertError(update(id, receipt(anna, 1, "2026-03-01", null), 0), 409, 105);
        assertError(send(delete("/api/admin/receipts/" + id).param("version", "0"), adminSession), 409, 105);
        Integer version = JsonPath.read(bodyOf(send(receiptsOf(anna), adminSession)), "$.receipts[0].version");
        send(delete("/api/admin/receipts/" + id).param("version", version.toString()), adminSession).andExpect(status().isNoContent());

        send(get("/api/admin/claims").param("memberId", anna.getId().toString()), adminSession)
                .andExpect(jsonPath("$.claims[0].status").value("OPEN"));
        assertThat(balance(anna, home)).isEqualTo(-1000);
        assertThat(logOf("RECEIPT").getLast()).startsWith("RECEIPT_DELETED|Anna Aas|summa 9,00");
    }

    @Test
    void oneCitysTreasurer_cannotReachOrMoveToAnotherCity() throws Exception {
        long id = add(receipt(anna, 100, "2026-03-01", null)).getFirst();
        MockHttpSession session = treasurerSession(other, PermissionLevelEnum.EDIT);

        send(in(other, get("/api/admin/receipts")), session).andExpect(status().isOk());
        assertError(send(get("/api/admin/receipts"), session), 403, 167);
        assertError(send(delete("/api/admin/receipts/" + id).param("version", "0"), session), 403, 167);
        MockHttpSession homeSession = treasurerSession(home, PermissionLevelEnum.EDIT);
        assertError(sendJson(put("/api/admin/receipts/" + id), homeSession, receipt(anna, 100, "2026-03-01", null)
                .replaceFirst("}$", ",\"cityId\":" + other.getId() + ",\"version\":0}")), 403, 167);
        assertThat(balance(anna, home)).isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"receipts\":[]}", "{\"receipts\":[{\"amountCents\":1}]}", "{\"receipts\":[{\"receiptDate\":\"2026-01-01\"}]}",
            "{\"receipts\":[{\"amountCents\":1,\"receiptDate\":\"20226-01-01\"}]}"})
    void invalidReceipts_areRefused(String body) throws Exception {
        sendJson(post("/api/admin/receipts"), adminSession, body).andExpect(status().isBadRequest());
    }

    // ---- sources ----

    @Test
    void source_mustBeActive_butAReceiptKeepsTheOneItHas() throws Exception {
        long source = createSource("Pank X");
        long id = add(receipt(anna, 100, "2026-03-01", "pank x")).getFirst();
        send(receiptsOf(anna), adminSession).andExpect(jsonPath("$.receipts[0].source").value("Pank X"));
        saveSource(source, "Pank X", "OTHER", false).andExpect(status().isOk());

        assertError(sendJson(post("/api/admin/receipts"), adminSession, body(receipt(anna, 1, "2026-03-01", "Pank X"))), 403, 170);
        assertError(sendJson(post("/api/admin/receipts"), adminSession, body(receipt(anna, 1, "2026-03-01", "Tundmatu"))), 403, 170);
        update(id, receipt(anna, 200, "2026-03-01", "Pank X"), 0).andExpect(status().isOk());
    }

    @Test
    void usedSource_keepsItsName_butItsGroupCanChange() throws Exception {
        long source = createSource("Pank Y");
        saveSource(source, "Pank Z", "OTHER", true).andExpect(status().isOk());
        add(receipt(anna, 100, "2026-03-01", "Pank Z"));

        assertError(saveSource(source, "Pank Q", "OTHER", true), 403, 172);
        saveSource(source, "PANK Z", "SWED_TARTU", true).andExpect(status().isOk()).andExpect(jsonPath("$.reportGroup").value("SWED_TARTU"));
        assertError(sendJson(post("/api/admin/receipt-sources"), adminSession, source("pank z", "OTHER", true)), 403, 171);
        assertError(saveSource(source, "swed tartu", "OTHER", true), 403, 171);
        assertError(saveSource(Long.MAX_VALUE, "Uus", "OTHER", true), 404, 101);
        assertError(sendJson(post("/api/admin/receipt-sources"), adminSession, "{}"), 400, 103);
        assertThat(logOf("RECEIPT").getLast()).isEqualTo("RECEIPT_SOURCE_UPDATED|PANK Z|nimi Pank Z → PANK Z; rühm Muu → Swed Tartu");
    }

    @Test
    void sources_areSharedByCities_andNeedTheReceiptsPage() throws Exception {
        MockHttpSession viewer = treasurerSession(other, PermissionLevelEnum.VIEW);

        send(get("/api/admin/receipt-sources"), viewer).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.name == 'Swed Tallinn')].active").value(true));
        assertError(sendJson(post("/api/admin/receipt-sources"), viewer, source("Uus", "OTHER", true)), 403, 167);
        sendJson(post("/api/admin/receipt-sources"), treasurerSession(other, PermissionLevelEnum.EDIT), source("Uus", "OTHER", true))
                .andExpect(status().isCreated());
    }

    // ---- requests ----

    private static String receipt(Member from, long amountCents, String date, String source) {
        return "{\"memberId\":" + (from == null ? "null" : from.getId()) + ",\"amountCents\":" + amountCents + ",\"receiptDate\":\"" + date
                + "\",\"source\":" + (source == null ? "null" : "\"" + source + "\"") + "}";
    }

    private static String body(String... receipts) {
        return "{\"receipts\":[" + String.join(",", receipts) + "]}";
    }

    private List<Integer> add(String... receipts) throws Exception {
        return JsonPath.read(bodyOf(sendJson(in(home, post("/api/admin/receipts")), adminSession, body(receipts))), "$.receiptIds");
    }

    private void claim(Member of, long amountCents) throws Exception {
        bodyOf(sendJson(in(home, post("/api/admin/claims")), adminSession, "{\"claims\":[{\"memberId\":" + of.getId() + ",\"amountCents\":" + amountCents
                + ",\"description\":\"Rent\",\"claimDate\":\"2026-03-01\"}]}"));
    }

    private ResultActions update(long id, String receipt, long version) throws Exception {
        return sendJson(put("/api/admin/receipts/" + id), adminSession,
                receipt.replaceFirst("}$", ",\"cityId\":" + home.getId() + ",\"version\":" + version + "}"));
    }

    private static MockHttpServletRequestBuilder receiptsOf(Member from) {
        return get("/api/admin/receipts").param("memberId", String.valueOf(from.getId()));
    }

    private List<Integer> amounts(MockHttpServletRequestBuilder request) throws Exception {
        return JsonPath.read(bodyOf(send(request, adminSession)), "$.receipts[*].amountCents");
    }

    private static String source(String name, String group, boolean active) {
        return "{\"name\":\"" + name + "\",\"reportGroup\":\"" + group + "\",\"active\":" + active + "}";
    }

    private long createSource(String name) throws Exception {
        return ((Number) JsonPath.read(bodyOf(sendJson(post("/api/admin/receipt-sources"), adminSession, source(name, "OTHER", true))), "$.sourceId")).longValue();
    }

    private ResultActions saveSource(long id, String name, String group, boolean active) throws Exception {
        return sendJson(put("/api/admin/receipt-sources/" + id), adminSession, source(name, group, active));
    }

    // B65
    @Test
    void note_isSavedShownSearchedAndLogged() throws Exception {
        String withNote = receipt(anna, 1500, "2026-03-01", null).replaceFirst("}$", ",\"note\":\" Vaata üle \"}");
        long id = add(withNote, receipt(anna, 700, "2026-03-02", null)).getFirst();

        assertThat(amounts(receiptsOf(anna).param("search", "VAATA"))).containsExactly(1500);
        update(id, withNote.replace("Vaata üle", "Korras"), 0).andExpect(jsonPath("$.note").value("Korras"));
        assertThat(entityManager.createQuery("select a.details from AuditLog a where a.targetId = :id and cast(a.action as string) = 'RECEIPT_UPDATED'",
                String.class).setParameter("id", id).getSingleResult()).isEqualTo("kommentaar Vaata üle → Korras");
    }

    // ---- helpers ----

    private Member member(String name, String registerName) {
        Member created = testSessions.createMember(MemberRoleEnum.MEMBER);
        created.setDisplayName(name);
        created.setRegisterName(registerName);
        forget();
        return created;
    }

    private MockHttpSession treasurerSession(City city, PermissionLevelEnum level) throws Exception {
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        MockHttpSession session = testSessions.passwordSession(treasurer);
        giveRole(treasurer, city, level);
        return session;
    }

    private void giveRole(Member treasurer, City city, PermissionLevelEnum level) {
        Role role = new Role();
        role.setName("Laekur " + UUID.randomUUID());
        role.setCity(city == null ? null : entityManager.find(City.class, city.getId()));
        role.getPermissions().put(AdminPageEnum.RECEIPTS, level);
        role.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(role);
        entityManager.persist(new MemberRole(treasurer.getId(), role.getId()));
        forget();
    }

    private long balance(Member of, City city) {
        entityManager.flush();
        return ((Number) entityManager.createNativeQuery("select coalesce(sum(balance_cents), 0) from member_balance where member_id = :m and city_id = :c")
                .setParameter("m", of.getId()).setParameter("c", city.getId()).getSingleResult()).longValue();
    }

    // "ACTION|target|details", the oldest first
    private List<String> logOf(String category) {
        return entityManager.createQuery("select cast(a.action as string) || '|' || a.targetName || '|' || coalesce(a.details, '') from AuditLog a "
                        + "where cast(a.category as string) = :category and a.actor.id = :admin order by a.id", String.class)
                .setParameter("category", category).setParameter("admin", admin.getId()).getResultList();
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
