package ee.revkassa.controller.admin.claim;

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
import jakarta.persistence.EntityManagerFactory;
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
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
 * B58: the treasurer's claims over the API: views, filters, adding, changing, deleting, rights and the activity log.
 * Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminClaimFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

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

    // ---- list ----

    @Test
    void list_showsTheSheetsColumns_theNewestFirst() throws Exception {
        add(home, claim(anna, 1500, "Liikmemaks", "2026-03-01"), claim(anna, 2000, "Rent", "2026-03-02"));
        receive(anna, home, 2000);

        send(claimsOf(anna), adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.claims.length()").value(2))
                .andExpect(jsonPath("$.claims[0].description").value("Rent"))
                .andExpect(jsonPath("$.claims[0].runningCents").value(3500))
                .andExpect(jsonPath("$.claims[0].remainingCents").value(1500))
                .andExpect(jsonPath("$.claims[0].status").value("PARTLY_SETTLED"))
                .andExpect(jsonPath("$.claims[0].settledOn").isEmpty())
                .andExpect(jsonPath("$.claims[0].dueDate").value("2026-03-23"))
                .andExpect(jsonPath("$.claims[0].memberName").value("Anna Aas"))
                .andExpect(jsonPath("$.claims[0].registerName").value("Aas, Anna"))
                .andExpect(jsonPath("$.claims[0].cityName").value(home.getName()))
                .andExpect(jsonPath("$.claims[0].type").value("MANUAL"))
                .andExpect(jsonPath("$.claims[1].status").value("SETTLED"))
                .andExpect(jsonPath("$.claims[1].settledOn").value("2026-04-01"));
    }

    @Test
    void views_openLeavesOutResignedMembers_settledIsByDescription() throws Exception {
        String word = "Vaade" + UUID.randomUUID();
        add(home, claim(anna, 100, word + " c", "2026-03-01"), claim(anna, 0, word + " b", "2026-03-01"), claim(boris, 100, word + " a", "2026-03-01"),
                claim(anna, 100, word + " d", "2026-03-01"));
        receive(anna, home, 100);
        entityManager.find(Member.class, boris.getId()).setResigned(true);
        forget();

        assertThat(descriptions(get("/api/admin/claims").param("search", word))).containsExactly(word + " d", word + " a", word + " b", word + " c");
        assertThat(descriptions(get("/api/admin/claims").param("search", word).param("view", "OPEN"))).containsExactly(word + " d");
        assertThat(descriptions(get("/api/admin/claims").param("search", word).param("view", "SETTLED"))).containsExactly(word + " b", word + " c");
        assertThat(descriptions(get("/api/admin/claims").param("search", word).param("view", "SETTLED").param("status", "OPEN"))).isEmpty();
        assertThat(descriptions(get("/api/admin/claims").param("search", word).param("status", "OPEN"))).containsExactly(word + " d", word + " a");
    }

    @Test
    void filters_narrowTheList_withoutChangingWhatIsLeft() throws Exception {
        add(home, claim(anna, 1000, "Veebruar", "2026-02-28"), withSource(claim(anna, 1000, "Märts", "2026-03-31"), "Kokkulepe"),
                claim(anna, 1000, "Aprill 100%", "2026-04-01"));
        receive(anna, home, 1500);

        send(claimsOf(anna).param("month", "2026-03"), adminSession)
                .andExpect(jsonPath("$.claims.length()").value(1)).andExpect(jsonPath("$.claims[0].remainingCents").value(500));
        assertThat(descriptions(claimsOf(anna).param("source", "kokkuLEPE"))).containsExactly("Märts");
        assertThat(descriptions(claimsOf(anna).param("source", "kokku"))).isEmpty();
        assertThat(descriptions(claimsOf(anna).param("search", "MÄR"))).containsExactly("Märts");
        assertThat(descriptions(claimsOf(anna).param("search", "0%"))).containsExactly("Aprill 100%");
        assertThat(descriptions(claimsOf(anna).param("search", "aas, a"))).hasSize(3);
        assertThat(descriptions(claimsOf(boris))).isEmpty();
    }

    @Test
    void sorting_bothWays_byEveryKindOfColumn() throws Exception {
        add(home, claim(anna, 200, "b", "2026-03-03"), claim(anna, 100, "C", "2026-03-01"), claim(anna, 300, "a", "2026-03-02"));

        assertThat(descriptions(claimsOf(anna).param("sort", "POSITION"))).containsExactly("b", "C", "a");
        assertThat(descriptions(claimsOf(anna).param("sort", "DESCRIPTION"))).containsExactly("a", "b", "C");
        assertThat(descriptions(claimsOf(anna).param("sort", "DESCRIPTION").param("descending", "true"))).containsExactly("C", "b", "a");
        assertThat(descriptions(claimsOf(anna).param("sort", "AMOUNT"))).containsExactly("C", "b", "a");
        assertThat(descriptions(claimsOf(anna).param("sort", "CLAIM_DATE").param("descending", "true"))).containsExactly("b", "a", "C");
        for (String sort : List.of("MEMBER", "SOURCE", "REMAINING", "DUE_DATE", "SETTLED_ON")) {
            assertThat(descriptions(claimsOf(anna).param("sort", sort))).hasSize(3);
        }
    }

    @Test
    void pages_haveFiftyClaims_eachOnce() throws Exception {
        String[] claims = new String[60];
        for (int i = 0; i < claims.length; i++) {
            claims[i] = claim(anna, 100, "nr " + i, "2026-03-01");
        }
        add(home, claims);

        List<String> first = descriptions(claimsOf(anna).param("sort", "AMOUNT"));
        send(claimsOf(anna).param("sort", "AMOUNT"), adminSession).andExpect(jsonPath("$.hasNext").value(true));
        List<String> second = descriptions(claimsOf(anna).param("sort", "AMOUNT").param("page", "1"));
        send(claimsOf(anna).param("page", "1"), adminSession).andExpect(jsonPath("$.hasNext").value(false));
        assertThat(first).hasSize(50).doesNotContainAnyElementsOf(second);
        assertThat(second).hasSize(10);
    }

    @ParameterizedTest
    @ValueSource(strings = {"view=X", "status=X", "sort=X", "month=2026", "page=-1", "memberId=x"})
    void invalidFilter_returns400(String filter) throws Exception {
        String[] parts = filter.split("=");
        send(get("/api/admin/claims").param(parts[0], parts[1]), adminSession).andExpect(status().isBadRequest());
    }

    // ---- adding ----

    @Test
    void add_oneOrMany_changesBalancesAndIsLogged() throws Exception {
        List<Integer> ids = add(home, claim(anna, 1500, " Rent ", "2026-03-01"), claim(boris, -300, "Parandus", "2026-03-01"));

        assertThat(ids).hasSize(2);
        assertThat(balance(anna, home)).isEqualTo(-1500);
        assertThat(balance(boris, home)).isEqualTo(300);
        assertThat(entityManager.createQuery("select count(distinct c.batchId) from Claim c where c.id in :ids", Long.class)
                .setParameter("ids", ids.stream().map(Integer::longValue).toList()).getSingleResult()).isEqualTo(1);
        assertThat(logOf("CLAIM")).hasSize(2).first().asString()
                .startsWith("CLAIM_ADDED|Anna Aas|summa 15,00").contains("mis Rent; kuupäev 01.03.2026; tähtaeg 22.03.2026");
    }

    @Test
    void add_withOneUnknownMember_addsNone() throws Exception {
        assertError(sendJson(in(home, post("/api/admin/claims")), adminSession, body(claim(anna, 1500, "Rent", "2026-03-01"),
                claim(anna, 1500, "Rent", "2026-03-01").replace("\"memberId\":" + anna.getId(), "\"memberId\":" + Long.MAX_VALUE))), 404, 101);
        // The request joined the test's transaction: marked to roll back = a real request would leave nothing
        EntityManagerHolder holder = (EntityManagerHolder) TransactionSynchronizationManager.getResource(entityManagerFactory);
        assertThat(holder.getEntityManager().getTransaction().getRollbackOnly()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"claims\":[]}", "{\"claims\":[null]}", "{\"claims\":[{}]}",
            "{\"claims\":[{\"memberId\":1,\"amountCents\":10000001,\"description\":\"x\",\"claimDate\":\"2026-01-01\"}]}",
            "{\"claims\":[{\"memberId\":1,\"amountCents\":1,\"description\":\" \",\"claimDate\":\"2026-01-01\"}]}",
            "{\"claims\":[{\"memberId\":1,\"amountCents\":1,\"description\":\"x\",\"claimDate\":\"0202-01-01\"}]}"})
    void invalidClaims_areRefused(String body) throws Exception {
        assertError(sendJson(post("/api/admin/claims"), adminSession, body), 400, 103);
    }

    // ---- changing and deleting ----

    @Test
    void update_postsTheDifference_andLogsOldAndNewValues() throws Exception {
        long id = add(home, claim(anna, 1500, "Rent", "2026-03-01")).getFirst();

        String updated = bodyOf(update(id, anna, home, 900, "Üür", 0, adminSession));

        assertThat(JsonPath.<Integer>read(updated, "$.version")).isPositive();
        assertThat(JsonPath.<String>read(updated, "$.description")).isEqualTo("Üür");
        assertThat(balance(anna, home)).isEqualTo(-900);
        assertThat(logOf("CLAIM").getLast()).startsWith("CLAIM_UPDATED|Anna Aas|summa 15,00").contains("→ 9,00").contains("mis Rent → Üür")
                .doesNotContain("kuupäev", "linn", "liige");
    }

    // B65
    @Test
    void transactionType_isSavedShownSearchedAndLogged() throws Exception {
        long id = add(home, claim(anna, 1500, "Rent", "2026-03-01").replaceFirst("}$", ",\"transactionType\":\" 03-2026 \"}")).getFirst();

        send(claimsOf(anna), adminSession).andExpect(jsonPath("$.claims[0].transactionType").value("03-2026"));
        assertThat(descriptions(claimsOf(anna).param("search", "03-20"))).containsExactly("Rent");
        // Left out = emptied
        update(id, anna, home, 1500, "Rent", 0, adminSession).andExpect(jsonPath("$.transactionType").isEmpty());
        assertThat(logOf("CLAIM").getLast()).contains("tehinguliik 03-2026 → –");
    }

    @Test
    void outdatedVersion_returns409_andChangesNothing() throws Exception {
        long id = add(home, claim(anna, 1500, "Rent", "2026-03-01")).getFirst();
        update(id, anna, home, 900, "Rent", 0, adminSession).andExpect(status().isOk());

        assertError(update(id, anna, home, 100, "Rent", 0, adminSession), 409, 105);
        assertError(send(delete("/api/admin/claims/" + id).param("version", "0"), adminSession), 409, 105);
        assertThat(balance(anna, home)).isEqualTo(-900);
    }

    @Test
    void delete_changesWhatIsLeftOfTheOthers_andIsLogged() throws Exception {
        long first = add(home, claim(anna, 1500, "Rent", "2026-03-01"), claim(anna, 1000, "Pidu", "2026-03-02")).getFirst();
        receive(anna, home, 1500);
        send(claimsOf(anna), adminSession).andExpect(jsonPath("$.claims[0].remainingCents").value(1000));

        send(delete("/api/admin/claims/" + first).param("version", "0"), adminSession).andExpect(status().isNoContent());

        send(claimsOf(anna), adminSession).andExpect(jsonPath("$.claims.length()").value(1))
                .andExpect(jsonPath("$.claims[0].remainingCents").value(0)).andExpect(jsonPath("$.claims[0].status").value("SETTLED"));
        assertThat(balance(anna, home)).isEqualTo(500);
        assertThat(logOf("CLAIM").getLast()).startsWith("CLAIM_DELETED|Anna Aas|summa 15,00").contains("mis Rent");
        assertError(send(delete("/api/admin/claims/" + first).param("version", "1"), adminSession), 404, 101);
        send(delete("/api/admin/claims/" + first), adminSession).andExpect(status().isBadRequest());
    }

    // ---- cities and rights ----

    @Test
    void cityFilter_andAllCitiesOnlyForARoleInEveryCity() throws Exception {
        add(home, claim(anna, 100, "Kodulinnas", "2026-03-01"));
        add(other, claim(anna, 200, "Teises linnas", "2026-03-01"));

        assertThat(descriptions(claimsOf(anna))).containsExactly("Teises linnas", "Kodulinnas");
        assertThat(descriptions(in(other, claimsOf(anna)))).containsExactly("Teises linnas");
        MockHttpSession session = treasurerSession(other, PermissionLevelEnum.VIEW);
        send(in(other, claimsOf(anna)), session).andExpect(status().isOk());
        assertError(send(in(home, claimsOf(anna)), session), 403, 167);
        assertError(send(claimsOf(anna), session), 403, 167);
        assertError(sendJson(in(other, post("/api/admin/claims")), session, body(claim(anna, 1, "x", "2026-03-01"))), 403, 167);
        send(claimsOf(anna), treasurerSession(null, PermissionLevelEnum.VIEW)).andExpect(status().isOk());
        assertError(send(claimsOf(anna).param("cityId", String.valueOf(Long.MAX_VALUE)), adminSession), 404, 101);
    }

    @Test
    void movingToAnotherCity_needsTheRightInBoth() throws Exception {
        long id = add(other, claim(anna, 100, "Rent", "2026-03-01")).getFirst();
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        MockHttpSession session = testSessions.passwordSession(treasurer);
        giveRole(treasurer, other, PermissionLevelEnum.EDIT);

        assertError(update(id, anna, home, 100, "Rent", 0, session), 403, 167);
        assertThat(balance(anna, other)).isEqualTo(-100);

        giveRole(treasurer, home, PermissionLevelEnum.EDIT);
        update(id, boris, home, 100, "Rent", 0, session).andExpect(status().isOk()).andExpect(jsonPath("$.cityId").value(home.getId()));
        assertThat(balance(anna, other)).isZero();
        assertThat(balance(boris, home)).isEqualTo(-100);
    }

    // ---- requests ----

    private static String claim(Member of, long amountCents, String description, String date) {
        return "{\"memberId\":" + of.getId() + ",\"amountCents\":" + amountCents + ",\"description\":\"" + description + "\",\"claimDate\":\"" + date + "\"}";
    }

    private static String withSource(String claim, String source) {
        return claim.replaceFirst("}$", ",\"source\":\"" + source + "\"}");
    }

    private static String body(String... claims) {
        return "{\"claims\":[" + String.join(",", claims) + "]}";
    }

    private List<Integer> add(City city, String... claims) throws Exception {
        return JsonPath.read(bodyOf(sendJson(in(city, post("/api/admin/claims")), adminSession, body(claims))), "$.claimIds");
    }

    private void receive(Member from, City city, long amountCents) throws Exception {
        bodyOf(sendJson(in(city, post("/api/admin/receipts")), adminSession, "{\"receipts\":[{\"memberId\":" + from.getId() + ",\"amountCents\":"
                + amountCents + ",\"receiptDate\":\"2026-04-01\"}]}"));
    }

    private ResultActions update(long id, Member to, City city, long amountCents, String description, long version, MockHttpSession session)
            throws Exception {
        return sendJson(put("/api/admin/claims/" + id), session, claim(to, amountCents, description, "2026-03-01")
                .replaceFirst("}$", ",\"cityId\":" + city.getId() + ",\"version\":" + version + "}"));
    }

    private static MockHttpServletRequestBuilder claimsOf(Member of) {
        return get("/api/admin/claims").param("memberId", String.valueOf(of.getId()));
    }

    private List<String> descriptions(MockHttpServletRequestBuilder request) throws Exception {
        return JsonPath.read(bodyOf(send(request, adminSession)), "$.claims[*].description");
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
        role.getPermissions().put(AdminPageEnum.CLAIMS, level);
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
