package ee.revkassa.controller.admin.log;

import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditCategoryEnum;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B46: the activity log is written with each change (and only when it succeeds), logins and logouts included, and
 * the admin reads it through GET /api/admin/logs with filters.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class AdminLogFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestData testData;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
    }

    // ---- logins ----

    @Test
    void passwordLogin_isLoggedWithWhoAndHow() {
        AuditLog login = onlyLineOf(admin, AuditActionEnum.LOGIN);

        assertThat(login.getCategory()).isEqualTo(AuditCategoryEnum.AUTH);
        assertThat(login.getActorName()).isEqualTo(admin.getDisplayName());
        assertThat(login.getLoginMethod()).isEqualTo(LoginMethodEnum.PASSWORD);
    }

    @Test
    void pinLogin_isLoggedWithTheTablet() throws Exception {
        MockHttpSession pinSession = testSessions.pinSession(MemberRoleEnum.MEMBER);
        Long memberId = memberIdOf(pinSession);

        AuditLog login = lines(memberId, AuditActionEnum.LOGIN).getFirst();
        assertThat(login.getLoginMethod()).isEqualTo(LoginMethodEnum.PIN);
        assertThat(login.getTargetType()).isEqualTo(AuditTargetTypeEnum.DEVICE);
        assertThat(login.getTargetName()).isEqualTo("Test tahvel");
    }

    // Written in its own transaction: the failed request rolls back, the log line stays
    @Test
    void wrongPassword_isLoggedAgainstTheAccount_withoutAnActor() throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);

        login(member.getEmail(), "wrong-password-1").andExpect(status().isForbidden());

        List<AuditLog> failed = targetLines(member.getId(), AuditActionEnum.LOGIN_FAILED);
        assertThat(failed).hasSize(1);
        assertThat(failed.getFirst().getActor()).isNull();
        assertThat(failed.getFirst().getDetails()).isEqualTo("vale parool");
        assertThat(failed.getFirst().getLoginMethod()).isEqualTo(LoginMethodEnum.PASSWORD);
    }

    @Test
    void unknownEmail_isLogged_withoutStoringTheTypedAddress() throws Exception {
        String typed = "nobody-" + System.nanoTime() + "@example.org";

        login(typed, "wrong-password-1").andExpect(status().isForbidden());

        assertThat(entityManager.createQuery("select count(a) from AuditLog a where a.details like :typed "
                        + "or a.targetName like :typed", Long.class)
                .setParameter("typed", "%" + typed + "%").getSingleResult()).isZero();
    }

    @Test
    void logout_isLogged() throws Exception {
        mockMvc.perform(post("/api/auth/logout").with(csrf()).session(adminSession)).andExpect(status().isNoContent());

        assertThat(lines(admin.getId(), AuditActionEnum.LOGOUT)).hasSize(1);
    }

    // ---- changes ----

    @Test
    void productChange_listsOnlyTheFieldsThatChanged() throws Exception {
        Product product = testData.product("Logi Lager", 250, 900, true);
        entityManager.flush();

        mockMvc.perform(put("/api/admin/products/" + product.getId()).with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Logi Lager","style":"%s","volumeMl":%d,"priceCents":280,"lowStockThreshold":%d,"sortOrder":900,
                                 "active":true,"version":%d}""".formatted(product.getStyle(), product.getVolumeMl(),
                                        product.getLowStockThreshold(), product.getVersion())))
                .andExpect(status().isOk());

        AuditLog line = onlyLineOf(admin, AuditActionEnum.PRODUCT_UPDATED);
        assertThat(line.getCategory()).isEqualTo(AuditCategoryEnum.PRODUCT);
        assertThat(line.getTargetId()).isEqualTo(product.getId());
        assertThat(line.getTargetName()).isEqualTo("Logi Lager");
        assertThat(line.getDetails()).isEqualTo("hind 2,50 € → 2,80 €");
    }

    @Test
    void failedChange_leavesNoLine() throws Exception {
        mockMvc.perform(post("/api/admin/cash/movements").with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"WITHDRAWAL\",\"amountCents\":999999999,\"note\":\"Panka\"}"))
                .andExpect(status().isBadRequest());

        assertThat(lines(admin.getId(), AuditActionEnum.CASH_WITHDRAWN)).isEmpty();
    }

    @Test
    void pinReset_isLogged_butNeverTheNewPin() throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        String pin = com.jayway.jsonpath.JsonPath.read(
                mockMvc.perform(post("/api/admin/members/" + member.getId() + "/pin").with(csrf()).session(adminSession))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString(), "$.pin");

        AuditLog line = onlyLineOf(admin, AuditActionEnum.PIN_RESET);
        assertThat(line.getTargetId()).isEqualTo(member.getId());
        assertThat(line.getDetails()).isNull();
        assertThat(entityManager.createQuery("select count(a) from AuditLog a where a.details like :pin", Long.class)
                .setParameter("pin", "%" + pin + "%").getSingleResult()).isZero();
    }

    @Test
    void balanceAdjustment_hasAmountAndNote() throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);

        mockMvc.perform(post("/api/admin/members/" + member.getId() + "/adjustments").with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountCents\":-150,\"note\":\"Katkine klaas\"}"))
                .andExpect(status().isCreated());

        AuditLog line = onlyLineOf(admin, AuditActionEnum.BALANCE_ADJUSTED);
        assertThat(line.getTargetName()).isEqualTo(member.getDisplayName());
        assertThat(line.getDetails()).isEqualTo("summa −1,50 €; märkus Katkine klaas");
    }

    // ---- GET /api/admin/logs ----

    @Test
    void logs_newestFirst_filteredByActor() throws Exception {
        adjust(100);
        adjust(200);

        getLogs("?actorId=" + admin.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries", hasSize(3)))
                .andExpect(jsonPath("$.entries[0].action").value("BALANCE_ADJUSTED"))
                .andExpect(jsonPath("$.entries[0].details").value("summa 2,00 €; märkus Logi test"))
                .andExpect(jsonPath("$.entries[0].actorName").value(admin.getDisplayName()))
                .andExpect(jsonPath("$.entries[0].category").value("BALANCE"))
                .andExpect(jsonPath("$.entries[0].loginMethod").value("PASSWORD"))
                .andExpect(jsonPath("$.entries[1].details").value("summa 1,00 €; märkus Logi test"))
                .andExpect(jsonPath("$.entries[2].action").value("LOGIN"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void logs_filteredByCategoryAndSearch_anyCase_percentIsPlainText() throws Exception {
        adjust(100);

        getLogs("?actorId=" + admin.getId() + "&category=BALANCE")
                .andExpect(jsonPath("$.entries", hasSize(1)));
        getLogs("?actorId=" + admin.getId() + "&search=LOGI TEST")
                .andExpect(jsonPath("$.entries", hasSize(1)));
        getLogs("?actorId=" + admin.getId() + "&search=%25")
                .andExpect(jsonPath("$.entries", hasSize(0)));
    }

    @Test
    void logs_filteredByDays() throws Exception {
        LocalDate today = LocalDate.now(ClockConfig.APP_ZONE);

        getLogs("?actorId=" + admin.getId() + "&from=" + today + "&to=" + today)
                .andExpect(jsonPath("$.entries", hasSize(1)));
        getLogs("?actorId=" + admin.getId() + "&to=" + today.minusDays(1))
                .andExpect(jsonPath("$.entries", hasSize(0)));
    }

    @Test
    void logs_fromAfterTo_returns400With142() throws Exception {
        getLogs("?from=2026-12-02&to=2026-12-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(142));
    }

    @Test
    void logs_unknownCategory_returns400() throws Exception {
        getLogs("?category=NOPE").andExpect(status().isBadRequest());
    }

    @Test
    void logs_byMemberOrAdminWithPin_returns403() throws Exception {
        mockMvc.perform(get("/api/admin/logs").session(testSessions.memberSession()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(118));
        mockMvc.perform(get("/api/admin/logs").session(testSessions.pinSession(MemberRoleEnum.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void logs_withoutSession_returns401() throws Exception {
        mockMvc.perform(get("/api/admin/logs")).andExpect(status().isUnauthorized());
    }

    // ---- helpers ----

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").with(csrf())
                .with(request -> {
                    request.setRemoteAddr("10.77.0." + (System.nanoTime() % 250 + 1));
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private void adjust(long amountCents) throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        mockMvc.perform(post("/api/admin/members/" + member.getId() + "/adjustments").with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountCents\":" + amountCents + ",\"note\":\"Logi test\"}"))
                .andExpect(status().isCreated());
    }

    private ResultActions getLogs(String query) throws Exception {
        return mockMvc.perform(get("/api/admin/logs" + query).session(adminSession));
    }

    private Long memberIdOf(MockHttpSession session) throws Exception {
        String body = mockMvc.perform(get("/api/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.memberId")).longValue();
    }

    private AuditLog onlyLineOf(Member actor, AuditActionEnum action) {
        List<AuditLog> lines = lines(actor.getId(), action);
        assertThat(lines).hasSize(1);
        return lines.getFirst();
    }

    private List<AuditLog> lines(Long actorId, AuditActionEnum action) {
        return entityManager.createQuery("select a from AuditLog a where a.actor.id = :actorId and a.action = :action "
                        + "order by a.id", AuditLog.class)
                .setParameter("actorId", actorId).setParameter("action", action).getResultList();
    }

    private List<AuditLog> targetLines(Long targetId, AuditActionEnum action) {
        return entityManager.createQuery("select a from AuditLog a where a.targetId = :targetId and a.action = :action",
                        AuditLog.class)
                .setParameter("targetId", targetId).setParameter("action", action).getResultList();
    }
}
