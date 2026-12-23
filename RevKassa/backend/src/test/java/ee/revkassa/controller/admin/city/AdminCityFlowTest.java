package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B51: cities (list, add, rename, deactivate) and a member's home city, through the real security chain and
 * PostgreSQL. Every city name gets a random suffix: names are unique.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminCityFlowTest {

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
    private String suffix;

    @BeforeEach
    void createAdmin() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        suffix = " " + UUID.randomUUID().toString().substring(0, 8);
        forget();
    }

    // ---- list ----

    @Test
    void list_showsActiveMemberCount() throws Exception {
        long cityId = create("Loendatav" + suffix);
        memberIn(cityId);
        memberIn(cityId).setActive(false);
        forget();

        send(get("/api/admin/cities"), adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath(cityPath(cityId) + ".name").value("Loendatav" + suffix))
                .andExpect(jsonPath(cityPath(cityId) + ".active").value(true))
                .andExpect(jsonPath(cityPath(cityId) + ".memberCount").value(1));
    }

    @Test
    void list_byMember_returns403() throws Exception {
        send(get("/api/admin/cities"), testSessions.memberSession())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(118));
    }

    @Test
    void list_byAdminWithPin_returns403() throws Exception {
        send(get("/api/admin/cities"), testSessions.pinSession(MemberRoleEnum.ADMIN))
                .andExpect(status().isForbidden());
    }

    // ---- create ----

    @Test
    void create_isActiveWithTrimmedNameAndLogged() throws Exception {
        String json = sendJson(post("/api/admin/cities"), adminSession, "{\"name\":\"  Tartu" + suffix + " \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tartu" + suffix))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.memberCount").value(0))
                .andReturn().getResponse().getContentAsString();

        long cityId = ((Number) JsonPath.read(json, "$.cityId")).longValue();
        assertThat(lastLogEntry().getAction()).isEqualTo(AuditActionEnum.CITY_CREATED);
        assertThat(lastLogEntry().getTargetId()).isEqualTo(cityId);
    }

    @Test
    void create_nameTakenInOtherCase_returns403() throws Exception {
        create("Kordus" + suffix);

        sendJson(post("/api/admin/cities"), adminSession, "{\"name\":\"KORDUS" + suffix.toUpperCase() + "\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(162));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"name\":\"   \"}", "{\"name\":\"123456789012345678901234567890123456789012345678901\"}"})
    void create_invalidName_returns400(String body) throws Exception {
        sendJson(post("/api/admin/cities"), adminSession, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(103));
    }

    @Test
    void create_byMember_returns403AndCreatesNothing() throws Exception {
        sendJson(post("/api/admin/cities"), testSessions.memberSession(), "{\"name\":\"Kuri" + suffix + "\"}")
                .andExpect(status().isForbidden());

        assertThat(cityCountNamed("Kuri" + suffix)).isZero();
    }

    // ---- update ----

    @Test
    void update_renamesAndDeactivates() throws Exception {
        long cityId = create("Vana" + suffix);

        update(cityId, "Uus" + suffix, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Uus" + suffix))
                .andExpect(jsonPath("$.active").value(false));

        City saved = entityManager.find(City.class, cityId);
        assertThat(saved.getName()).isEqualTo("Uus" + suffix);
        assertThat(saved.getActive()).isFalse();
        assertThat(lastLogEntry().getAction()).isEqualTo(AuditActionEnum.CITY_UPDATED);
    }

    @Test
    void update_deactivatedCityKeepsItsMembers() throws Exception {
        long cityId = create("Mahavõetav" + suffix);
        Member member = memberIn(cityId);
        forget();

        update(cityId, "Mahavõetav" + suffix, false).andExpect(status().isOk());

        assertThat(entityManager.find(Member.class, member.getId()).getHomeCity().getId()).isEqualTo(cityId);
    }

    @Test
    void update_nameOfAnotherCity_returns403() throws Exception {
        create("Esimene" + suffix);
        long otherId = create("Teine" + suffix);

        update(otherId, "esimene" + suffix, true)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(162));
    }

    @Test
    void update_ownNameInOtherCase_isAllowed() throws Exception {
        long cityId = create("Suurtäht" + suffix);

        update(cityId, "SUURTÄHT" + suffix, true).andExpect(status().isOk());
    }

    @Test
    void update_lastActiveCity_returns403AndStaysActive() throws Exception {
        long cityId = create("Viimane" + suffix);
        deactivateAllCitiesExcept(cityId);

        update(cityId, "Viimane" + suffix, false)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(163));

        assertThat(entityManager.find(City.class, cityId).getActive()).isTrue();
    }

    @Test
    void update_unknownCity_returns404() throws Exception {
        update(Long.MAX_VALUE, "Kadunud" + suffix, true).andExpect(status().isNotFound());
    }

    @Test
    void update_byMember_returns403AndKeepsName() throws Exception {
        long cityId = create("Kaitstud" + suffix);

        sendJson(put("/api/admin/cities/" + cityId), testSessions.memberSession(),
                "{\"name\":\"Muudetud" + suffix + "\",\"active\":true}")
                .andExpect(status().isForbidden());

        assertThat(entityManager.find(City.class, cityId).getName()).isEqualTo("Kaitstud" + suffix);
    }

    // ---- a member's home city ----

    @Test
    void createMember_withoutCity_getsFirstActiveCity() throws Exception {
        long firstActiveId = firstActiveCityId();

        createMember(memberBody(newEmail(), null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.member.homeCityId").value(Math.toIntExact(firstActiveId)));
    }

    @Test
    void createMember_withCity_getsThatCity() throws Exception {
        long cityId = create("Kodune" + suffix);

        createMember(memberBody(newEmail(), cityId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.member.homeCityId").value(Math.toIntExact(cityId)))
                .andExpect(jsonPath("$.member.homeCityName").value("Kodune" + suffix));
    }

    @Test
    void createMember_withInactiveCity_returns403() throws Exception {
        City inactive = testData.city("Suletud" + suffix, false);
        forget();

        createMember(memberBody(newEmail(), inactive.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(164));
    }

    @Test
    void createMember_withUnknownCity_returns404() throws Exception {
        createMember(memberBody(newEmail(), Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    void updateMember_changesHomeCityAndLogsIt() throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        long cityId = create("Uus kodu" + suffix);

        updateMember(member, cityId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCityId").value(Math.toIntExact(cityId)));

        assertThat(entityManager.find(Member.class, member.getId()).getHomeCity().getId()).isEqualTo(cityId);
        assertThat(lastLogEntry().getDetails()).contains("kodulinn");
    }

    @Test
    void updateMember_withoutCity_keepsHomeCity() throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        long homeCityId = member.getHomeCity().getId();
        forget();

        updateMember(member, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCityId").value(Math.toIntExact(homeCityId)));
    }

    @Test
    void updateMember_toInactiveCity_returns403() throws Exception {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        City inactive = testData.city("Suletud" + suffix, false);
        forget();

        updateMember(member, inactive.getId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(164));
    }

    @Test
    void updateMember_livingInDeactivatedCity_canStillBeEdited() throws Exception {
        long cityId = create("Endine" + suffix);
        Member member = memberIn(cityId);
        update(cityId, "Endine" + suffix, false).andExpect(status().isOk());

        updateMember(member, cityId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCityId").value(Math.toIntExact(cityId)));
    }

    // ---- helpers ----

    private long create(String name) throws Exception {
        String json = sendJson(post("/api/admin/cities"), adminSession, "{\"name\":\"" + name + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.cityId")).longValue();
    }

    private ResultActions update(long cityId, String name, boolean active) throws Exception {
        return sendJson(put("/api/admin/cities/" + cityId), adminSession,
                "{\"name\":\"" + name + "\",\"active\":" + active + "}");
    }

    private ResultActions createMember(String body) throws Exception {
        return sendJson(post("/api/admin/members"), adminSession, body);
    }

    private static String memberBody(String email, Long homeCityId) {
        return "{\"displayName\":\"Linna liige\",\"email\":\"" + email + "\",\"role\":\"MEMBER\",\"feeExempt\":false"
                + (homeCityId == null ? "" : ",\"homeCityId\":" + homeCityId) + "}";
    }

    // Keeps everything but the home city as it is
    private ResultActions updateMember(Member member, Long homeCityId) throws Exception {
        Member current = entityManager.find(Member.class, member.getId());
        return sendJson(put("/api/admin/members/" + member.getId()), adminSession,
                "{\"displayName\":\"" + current.getDisplayName() + "\",\"email\":\"" + current.getEmail()
                        + "\",\"role\":\"" + current.getRole() + "\",\"active\":true,\"feeExempt\":false"
                        + ",\"levelId\":" + current.getLevel().getId() + ",\"version\":" + current.getVersion()
                        + (homeCityId == null ? "" : ",\"homeCityId\":" + homeCityId) + "}");
    }

    private Member memberIn(long cityId) {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        member.setHomeCity(entityManager.find(City.class, cityId));
        entityManager.flush();
        return member;
    }

    private static String newEmail() {
        return "linna-liige-" + UUID.randomUUID() + "@example.org";
    }

    private long firstActiveCityId() {
        return entityManager.createQuery("select min(c.id) from City c where c.active = true", Long.class)
                .getSingleResult();
    }

    // Inside the test transaction only: rolled back afterwards like everything else
    private void deactivateAllCitiesExcept(long cityId) {
        entityManager.createQuery("update City c set c.active = false where c.id <> :id")
                .setParameter("id", cityId)
                .executeUpdate();
        forget();
    }

    private long cityCountNamed(String name) {
        return entityManager.createQuery("select count(c) from City c where c.name = :name", Long.class)
                .setParameter("name", name).getSingleResult();
    }

    private AuditLog lastLogEntry() {
        return entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(1).getSingleResult();
    }

    private static String cityPath(long cityId) {
        return "$[?(@.cityId == " + cityId + ")]";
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
