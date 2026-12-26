package ee.revkassa.controller.admin.role;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B54: roles with permissions per admin page, and giving them to members, through the real security chain and
 * PostgreSQL. Every role name gets a random suffix: names are unique.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class AdminRoleFlowTest {

    private static final String PAYMENTS_VIEW = "{\"page\":\"PAYMENTS\",\"level\":\"VIEW\"}";
    private static final String PAYMENTS_EDIT = "{\"page\":\"PAYMENTS\",\"level\":\"EDIT\"}";
    private static final String CASH_EDIT = "{\"page\":\"CASH\",\"level\":\"EDIT\"}";
    private static final String LOGS_VIEW = "{\"page\":\"LOGS\",\"level\":\"VIEW\"}";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;

    private MockHttpSession adminSession;
    private Member member;
    private City city;
    private String suffix;

    @BeforeEach
    void createAdminMemberAndCity() throws Exception {
        adminSession = testSessions.adminSession();
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        suffix = " " + UUID.randomUUID().toString().substring(0, 8);
        city = testData.city("Rollilinn" + suffix, true);
        forget();
    }

    // ---- create ----

    @Test
    void create_withCity_savesPermissionsInMenuOrderAndLogsThem() throws Exception {
        String json = bodyOf(create(role("  Laekur" + suffix + " ", city.getId(), LOGS_VIEW, CASH_EDIT, PAYMENTS_VIEW))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Laekur" + suffix))
                .andExpect(jsonPath("$.cityId").value(city.getId()))
                .andExpect(jsonPath("$.cityName").value(city.getName()))
                .andExpect(jsonPath("$.memberCount").value(0)));

        assertThat(pagesAndLevels(json, "$")).containsExactly("PAYMENTS VIEW", "CASH EDIT", "LOGS VIEW");
        AuditLog entry = lastLogEntry();
        assertThat(entry.getAction()).isEqualTo(AuditActionEnum.ROLE_CREATED);
        assertThat(entry.getTargetId()).isEqualTo(idIn(json));
        assertThat(entry.getCity().getId()).isEqualTo(city.getId());
        assertThat(entry.getDetails()).isEqualTo("linn " + city.getName()
                + "; Maksed – → vaatab; Kassa – → muudab; Logid – → vaatab");
    }

    @Test
    void create_withoutCity_isForEveryCity() throws Exception {
        create(role("Kõikjal" + suffix, null, PAYMENTS_VIEW))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cityId").isEmpty())
                .andExpect(jsonPath("$.cityName").isEmpty());

        assertThat(lastLogEntry().getDetails()).startsWith("linn kõik linnad");
        assertThat(lastLogEntry().getCity()).isNull();
    }

    @ParameterizedTest
    @EnumSource(AdminPageEnum.class)
    void create_everyPageIsAllowedByTheDatabase(AdminPageEnum page) throws Exception {
        create(role("Leht" + suffix, null, "{\"page\":\"" + page + "\",\"level\":\"EDIT\"}")).andExpect(status().isCreated());
    }

    @Test
    void create_nameTakenInOtherCase_returns403() throws Exception {
        createdId(role("Kordus" + suffix, null, PAYMENTS_VIEW));

        create(role("KORDUS" + suffix.toUpperCase(), null, PAYMENTS_VIEW))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(165));
    }

    @Test
    void create_samePageTwice_returns400() throws Exception {
        create(role("Topelt" + suffix, null, PAYMENTS_VIEW, PAYMENTS_EDIT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(166));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{}|103",
            "{\"name\":\"  \",\"permissions\":[{\"page\":\"CASH\",\"level\":\"VIEW\"}]}|103",
            "{\"name\":\"123456789012345678901234567890123456789012345678901\",\"permissions\":[{\"page\":\"CASH\",\"level\":\"VIEW\"}]}|103",
            "{\"name\":\"Tühi\",\"permissions\":[]}|103",
            "{\"name\":\"Tühi\",\"permissions\":[null]}|103",
            "{\"name\":\"Lehetu\",\"permissions\":[{\"level\":\"VIEW\"}]}|103",
            "{\"name\":\"Tasemeta\",\"permissions\":[{\"page\":\"CASH\"}]}|103",
            "{\"name\":\"Tundmatu\",\"permissions\":[{\"page\":\"ROLES\",\"level\":\"EDIT\"}]}|104",
            "{\"name\":\"Tundmatu\",\"permissions\":[{\"page\":\"CASH\",\"level\":\"ADMIN\"}]}|104"})
    void create_invalid_returns400(String body, int errorCode) throws Exception {
        create(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(errorCode));
    }

    @Test
    void create_inactiveCity_returns403_andUnknownCity404() throws Exception {
        City closed = testData.city("Suletud" + suffix, false);

        create(role("Suletud" + suffix, closed.getId(), PAYMENTS_VIEW))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(164));
        create(role("Kadunud" + suffix, Long.MAX_VALUE, PAYMENTS_VIEW)).andExpect(status().isNotFound());
    }

    // ---- update ----

    @Test
    void update_replacesNameCityAndPermissions_andLogsOnlyTheChanges() throws Exception {
        long roleId = createdId(role("Vana" + suffix, city.getId(), PAYMENTS_VIEW, CASH_EDIT));

        String json = bodyOf(update(roleId, updated("Uus" + suffix, null, 0, PAYMENTS_EDIT, LOGS_VIEW))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Uus" + suffix))
                .andExpect(jsonPath("$.cityId").isEmpty()));

        assertThat(pagesAndLevels(json, "$")).containsExactly("PAYMENTS EDIT", "LOGS VIEW");
        assertThat(savedPermissions(roleId)).containsExactlyInAnyOrder("PAYMENTS EDIT", "LOGS VIEW");
        assertThat(lastLogEntry().getAction()).isEqualTo(AuditActionEnum.ROLE_UPDATED);
        assertThat(lastLogEntry().getDetails()).isEqualTo("nimi Vana" + suffix + " → Uus" + suffix + "; linn " + city.getName()
                + " → kõik linnad; Maksed vaatab → muudab; Kassa muudab → –; Logid – → vaatab");
    }

    // The rights are what matters most in a role: an old form must not bring them back
    @Test
    void update_withTheVersionBeforeAPermissionChange_returns409AndKeepsTheRights() throws Exception {
        long roleId = createdId(role("Versioon" + suffix, null, PAYMENTS_VIEW));
        update(roleId, updated("Versioon" + suffix, null, 0, LOGS_VIEW))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));

        update(roleId, updated("Versioon" + suffix, null, 0, PAYMENTS_EDIT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value(105));

        assertThat(savedPermissions(roleId)).containsExactly("LOGS VIEW");
    }

    @Test
    void update_nameOfAnotherRole_returns403_butOwnNameInOtherCaseIsAllowed() throws Exception {
        createdId(role("Esimene" + suffix, null, PAYMENTS_VIEW));
        long roleId = createdId(role("Teine" + suffix, null, PAYMENTS_VIEW));

        update(roleId, updated("esimene" + suffix, null, 0, PAYMENTS_VIEW))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(165));
        update(roleId, updated("TEINE" + suffix, null, 0, PAYMENTS_VIEW)).andExpect(status().isOk());
    }

    @Test
    void update_deactivatedCity_canBeKeptButNotChosen() throws Exception {
        long ownId = createdId(role("Oma" + suffix, city.getId(), PAYMENTS_VIEW));
        long otherId = createdId(role("Muu" + suffix, null, PAYMENTS_VIEW));
        entityManager.find(City.class, city.getId()).setActive(false);
        forget();

        update(ownId, updated("Oma" + suffix, city.getId(), 0, PAYMENTS_EDIT)).andExpect(status().isOk());
        update(otherId, updated("Muu" + suffix, city.getId(), 0, PAYMENTS_VIEW))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(164));
    }

    @Test
    void update_withoutVersion_returns400_andUnknownRole404() throws Exception {
        long roleId = createdId(role("Roll" + suffix, null, PAYMENTS_VIEW));

        update(roleId, role("Roll" + suffix, null, PAYMENTS_VIEW)).andExpect(status().isBadRequest());
        update(Long.MAX_VALUE, updated("Kadunud" + suffix, null, 0, PAYMENTS_VIEW)).andExpect(status().isNotFound());
    }

    // ---- giving roles to a member ----

    @Test
    void memberRoles_areReplacedShownWithTheMemberAndLogged() throws Exception {
        long first = createdId(role("A" + suffix, null, PAYMENTS_VIEW));
        long second = createdId(role("B" + suffix, city.getId(), CASH_EDIT));
        long third = createdId(role("C" + suffix, null, LOGS_VIEW));
        saveRoles(first, second).andExpect(status().isOk()).andExpect(jsonPath("$.roles.length()").value(2));

        saveRoles(third, second, third)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(member.getId()))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.roles[0].name").value("B" + suffix))
                .andExpect(jsonPath("$.roles[1].roleId").value(third));

        AuditLog entry = lastLogEntry();
        assertThat(entry.getAction()).isEqualTo(AuditActionEnum.MEMBER_ROLES_SAVED);
        assertThat(entry.getTargetId()).isEqualTo(member.getId());
        assertThat(entry.getDetails()).isEqualTo("rollid A" + suffix + ", B" + suffix + " → B" + suffix + ", C" + suffix);
        assertThat(roleNamesInMemberList()).containsExactly("B" + suffix, "C" + suffix);
    }

    @Test
    void memberRoles_emptyList_takesAllAway() throws Exception {
        saveRoles(createdId(role("Ajutine" + suffix, null, PAYMENTS_VIEW))).andExpect(status().isOk());

        saveRoles().andExpect(status().isOk()).andExpect(jsonPath("$.roles").isEmpty());

        assertThat(roleNamesInMemberList()).isEmpty();
    }

    @Test
    void memberRoles_surviveEditingTheMember() throws Exception {
        saveRoles(createdId(role("Püsiv" + suffix, null, PAYMENTS_VIEW))).andExpect(status().isOk());
        Member saved = entityManager.find(Member.class, member.getId());

        sendJson(put("/api/admin/members/" + member.getId()), adminSession, "{\"email\":\"" + saved.getEmail()
                + "\",\"displayName\":\"Uus Nimi\",\"role\":\"MEMBER\",\"active\":true,\"feeExempt\":false,\"levelId\":"
                + saved.getLevel().getId() + ",\"version\":" + saved.getVersion() + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0].name").value("Püsiv" + suffix));
    }

    @Test
    void memberRoles_oneUnknownRole_returns404AndChangesNothing() throws Exception {
        long roleId = createdId(role("Olemas" + suffix, null, PAYMENTS_VIEW));

        saveRoles(roleId, Long.MAX_VALUE).andExpect(status().isNotFound());

        assertThat(roleNamesInMemberList()).isEmpty();
    }

    @Test
    void memberRoles_unknownMember_returns404_andMissingList400() throws Exception {
        sendJson(put("/api/admin/members/" + Long.MAX_VALUE + "/roles"), adminSession, "{\"roleIds\":[]}")
                .andExpect(status().isNotFound());
        sendJson(put("/api/admin/members/" + member.getId() + "/roles"), adminSession, "{}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(103));
    }

    // ---- list and delete ----

    @Test
    void list_countsEveryoneWithTheRole_alsoInactive() throws Exception {
        long roleId = createdId(role("Loendatav" + suffix, city.getId(), CASH_EDIT, PAYMENTS_VIEW));
        saveRoles(roleId).andExpect(status().isOk());
        entityManager.find(Member.class, member.getId()).setActive(false);
        forget();
        String path = "$[?(@.roleId == " + roleId + ")]";

        String json = bodyOf(send(get("/api/admin/roles"), adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath(path + ".memberCount").value(1))
                .andExpect(jsonPath(path + ".cityName").value(city.getName())));

        assertThat(pagesAndLevels(json, path)).containsExactly("PAYMENTS VIEW", "CASH EDIT");
    }

    @Test
    void delete_roleInUse_takesItFromItsMembersAndLogsWhoHadIt() throws Exception {
        long roleId = createdId(role("Kustutatav" + suffix, null, PAYMENTS_VIEW));
        long keptId = createdId(role("Jääv" + suffix, null, LOGS_VIEW));
        saveRoles(roleId, keptId).andExpect(status().isOk());

        send(delete("/api/admin/roles/" + roleId), adminSession).andExpect(status().isNoContent());

        assertThat(roleNamesInMemberList()).containsExactly("Jääv" + suffix);
        assertThat(savedPermissions(roleId)).isEmpty();
        AuditLog entry = lastLogEntry();
        assertThat(entry.getAction()).isEqualTo(AuditActionEnum.ROLE_DELETED);
        assertThat(entry.getTargetName()).isEqualTo("Kustutatav" + suffix);
        assertThat(entry.getDetails()).isEqualTo("liikmeid 1; kellel oli " + member.getDisplayName());
        send(delete("/api/admin/roles/" + roleId), adminSession).andExpect(status().isNotFound());
    }

    // ---- access ----

    @Test
    void everyRequest_byMemberOrAdminWithPin_returns403AndChangesNothing() throws Exception {
        long roleId = createdId(role("Kaitstud" + suffix, null, PAYMENTS_VIEW));

        for (MockHttpSession session : List.of(testSessions.memberSession(), testSessions.pinSession(MemberRoleEnum.ADMIN))) {
            send(get("/api/admin/roles"), session).andExpect(status().isForbidden());
            sendJson(post("/api/admin/roles"), session, role("Kuri" + suffix, null, PAYMENTS_EDIT)).andExpect(status().isForbidden());
            sendJson(put("/api/admin/roles/" + roleId), session, updated("Kuri" + suffix, null, 0, PAYMENTS_EDIT))
                    .andExpect(status().isForbidden());
            send(delete("/api/admin/roles/" + roleId), session).andExpect(status().isForbidden());
            sendJson(put("/api/admin/members/" + member.getId() + "/roles"), session, "{\"roleIds\":[" + roleId + "]}")
                    .andExpect(status().isForbidden());
        }

        assertThat(savedPermissions(roleId)).containsExactly("PAYMENTS VIEW");
        assertThat(roleNamesInMemberList()).isEmpty();
    }

    // ---- helpers ----

    private static String role(String name, Long cityId, String... permissions) {
        return "{\"name\":\"" + name + "\",\"cityId\":" + cityId + ",\"permissions\":[" + String.join(",", permissions) + "]}";
    }

    private static String updated(String name, Long cityId, long version, String... permissions) {
        return role(name, cityId, permissions).replaceFirst("}$", ",\"version\":" + version + "}");
    }

    private ResultActions create(String body) throws Exception {
        return sendJson(post("/api/admin/roles"), adminSession, body);
    }

    private long createdId(String body) throws Exception {
        return idIn(bodyOf(create(body).andExpect(status().isCreated())));
    }

    private ResultActions update(long roleId, String body) throws Exception {
        return sendJson(put("/api/admin/roles/" + roleId), adminSession, body);
    }

    private ResultActions saveRoles(Long... roleIds) throws Exception {
        return sendJson(put("/api/admin/members/" + member.getId() + "/roles"), adminSession,
                "{\"roleIds\":" + List.of(roleIds) + "}");
    }

    private List<String> roleNamesInMemberList() throws Exception {
        return JsonPath.read(bodyOf(send(get("/api/admin/members"), adminSession).andExpect(status().isOk())),
                "$[?(@.memberId == " + member.getId() + ")].roles[*].name");
    }

    // "CASH EDIT" in the order of the response
    private static List<String> pagesAndLevels(String json, String rolePath) {
        List<String> pages = JsonPath.read(json, rolePath + ".permissions[*].page");
        List<String> levels = JsonPath.read(json, rolePath + ".permissions[*].level");
        return IntStream.range(0, pages.size()).mapToObj(i -> pages.get(i) + " " + levels.get(i)).toList();
    }

    @SuppressWarnings("unchecked")
    private List<String> savedPermissions(long roleId) {
        return entityManager.createNativeQuery("select page || ' ' || level from role_permission where role_id = :id")
                .setParameter("id", roleId).getResultList();
    }

    private static long idIn(String json) {
        return ((Number) JsonPath.read(json, "$.roleId")).longValue();
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private AuditLog lastLogEntry() {
        return entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(1).getSingleResult();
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
