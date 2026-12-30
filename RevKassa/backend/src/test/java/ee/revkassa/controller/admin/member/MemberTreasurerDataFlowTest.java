package ee.revkassa.controller.admin.member;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.infrastructure.security.PinService;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.MainUnitEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.passwordtoken.PasswordToken;
import ee.revkassa.persistence.role.AdminPageEnum;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// B56: the treasurer's data of a member, and members without an email
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class MemberTreasurerDataFlowTest {

    private static final String NOTHING = "{\"resigned\":false,\"deceased\":false,\"disciplined\":false}";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private FakeMailer fakeMailer;
    @Autowired
    private PinService pinService;
    @Autowired
    private EntityManager entityManager;

    private Member member;
    private Member admin;
    private MockHttpSession adminSession;
    private City convent;
    private City residence;
    private String registerName;

    @BeforeEach
    void createMemberAndAdmin() throws Exception {
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        convent = testData.city("Konvent " + UUID.randomUUID(), true);
        residence = testData.city("Elukoht " + UUID.randomUUID(), true);
        registerName = "Õunapuu, Test " + UUID.randomUUID();
        fakeMailer.clear();
        forget();
    }

    // ---- without an email ----

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"email\":null", ",\"email\":\"\""})
    void create_withoutEmail_savesMemberWithoutPinAndSendsNothing(String email) throws Exception {
        String json = sendJson(post("/api/admin/members"),
                "{\"displayName\":\"Postita\",\"role\":\"MEMBER\"" + email + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pin").isEmpty())
                .andExpect(jsonPath("$.member.email").isEmpty())
                .andExpect(jsonPath("$.member.treasurer.resigned").value(false))
                .andReturn().getResponse().getContentAsString();

        Member created = entityManager.find(Member.class, ((Number) JsonPath.read(json, "$.member.memberId")).longValue());
        assertThat(created.getEmail()).isNull();
        assertThat(created.getPinHmac()).isNull();
        assertThat(created.getPinChangedAt()).isNull();
        assertThat(fakeMailer.sent()).isEmpty();
    }

    @Test
    void create_twoMembersWithoutEmail_isAllowed() throws Exception {
        for (int i = 0; i < 2; i++) {
            sendJson(post("/api/admin/members"), "{\"displayName\":\"Postita\",\"role\":\"MEMBER\"}")
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void adminWithoutEmail_isRefused() throws Exception {
        sendJson(post("/api/admin/members"), "{\"displayName\":\"Admin\",\"role\":\"ADMIN\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(168));
        update(admin, null, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(168));

        assertThat(reload(admin).getEmail()).isNotNull();
    }

    @Test
    void invite_withoutEmail_returns403AndKeepsNoLink() throws Exception {
        removeEmail(member);

        send(post("/api/admin/members/" + member.getId() + "/invite"), adminSession)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(168));

        assertThat(openLinks(member)).isEmpty();
        assertThat(fakeMailer.sent()).isEmpty();
    }

    @Test
    void removedEmail_closesLinksAndPasswordLogin() throws Exception {
        String oldEmail = member.getEmail();
        send(post("/api/admin/members/" + member.getId() + "/invite"), adminSession).andExpect(status().isNoContent());
        assertThat(openLinks(member)).hasSize(1);

        update(member, "", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").isEmpty());

        assertThat(openLinks(member)).isEmpty();
        for (String email : List.of(oldEmail, "null")) {
            mockMvc.perform(post("/api/auth/login").with(csrf())
                            .with(request -> {
                                request.setRemoteAddr("10.156.0.1");
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"" + TestSessions.PASSWORD + "\"}"))
                    .andExpect(status().is4xxClientError());
        }
    }

    @Test
    void memberWithoutPin_noPinMatches_untilTheAdminGivesOne() throws Exception {
        entityManager.find(Member.class, member.getId()).setPinHmac(null);
        forget();
        assertThat(pinService.matches("123456", reload(member).getPinHmac())).isFalse();

        String json = send(post("/api/admin/members/" + member.getId() + "/pin"), adminSession)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(pinService.matches(JsonPath.read(json, "$.pin"), reload(member).getPinHmac())).isTrue();
    }

    // ---- the treasurer's data ----

    @Test
    void update_savesAllTreasurerDataAndLogsIt() throws Exception {
        update(member, member.getEmail(), fullData())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.treasurer.registerName").value(registerName))
                .andExpect(jsonPath("$.treasurer.mainUnit").value("ACTIVE"))
                .andExpect(jsonPath("$.treasurer.conventCityId").value(convent.getId()))
                .andExpect(jsonPath("$.treasurer.conventCityName").value(convent.getName()))
                .andExpect(jsonPath("$.treasurer.residenceCityName").value(residence.getName()))
                .andExpect(jsonPath("$.treasurer.resigned").value(true))
                .andExpect(jsonPath("$.treasurer.resignedOn").value("2030-01-02"))
                .andExpect(jsonPath("$.treasurer.duesExemptUntil").value("2030-06-15"))
                .andExpect(jsonPath("$.treasurer.repartExemptUntil").value("9999-12-31"))
                .andExpect(jsonPath("$.treasurer.agreement").value("Maksab osadena"))
                .andExpect(jsonPath("$.treasurer.comment").value("Helista"))
                .andExpect(jsonPath("$.treasurer.disciplined").value(true));

        Member saved = reload(member);
        assertThat(saved.getMainUnit()).isEqualTo(MainUnitEnum.ACTIVE);
        assertThat(saved.getResidenceCity().getId()).isEqualTo(residence.getId());
        assertThat(saved.getRepartExemptUntil()).isEqualTo(Member.UNLIMITED);
        assertThat(saved.getDuesExemptUntil()).isEqualTo(LocalDate.of(2030, 6, 15));
        assertThat(lastLogDetails(member)).contains("üksus – → tegevkonvent", "liikmemaksu vabastus kuni – → 15.06.2030",
                "reparti vabastus kuni – → tähtajatu", "juhtsitud ei → jah");
    }

    @Test
    void create_savesTreasurerData() throws Exception {
        String json = sendJson(post("/api/admin/members"),
                "{\"displayName\":\"Uus\",\"role\":\"MEMBER\",\"treasurer\":" + fullData() + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.member.treasurer.registerName").value(registerName))
                .andReturn().getResponse().getContentAsString();

        Member created = entityManager.find(Member.class, ((Number) JsonPath.read(json, "$.member.memberId")).longValue());
        assertThat(created.getConventCity().getId()).isEqualTo(convent.getId());
        assertThat(lastLogDetails(created)).contains("juhtsitud ei → jah");
    }

    // The member form does not know the new data until F60
    @Test
    void update_withoutTreasurer_keepsTheData_andAnEmptyOneClearsIt() throws Exception {
        update(member, member.getEmail(), fullData()).andExpect(status().isOk());

        update(member, member.getEmail(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.treasurer.registerName").value(registerName))
                .andExpect(jsonPath("$.treasurer.disciplined").value(true));

        update(member, member.getEmail(), NOTHING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.treasurer.registerName").isEmpty())
                .andExpect(jsonPath("$.treasurer.conventCityId").isEmpty())
                .andExpect(jsonPath("$.treasurer.resignedOn").isEmpty())
                .andExpect(jsonPath("$.treasurer.disciplined").value(false));
    }

    @Test
    void resigned_dateMayBeUnknown_butADateNeedsResigned() throws Exception {
        update(member, member.getEmail(), "{\"resigned\":true,\"deceased\":false,\"disciplined\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.treasurer.resigned").value(true))
                .andExpect(jsonPath("$.treasurer.resignedOn").isEmpty());

        update(member, member.getEmail(),
                "{\"resigned\":false,\"resignedOn\":\"2030-01-02\",\"deceased\":false,\"disciplined\":false}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(103));
    }

    @Test
    void registerName_takenInOtherCase_returns403_ownIsFine() throws Exception {
        update(member, member.getEmail(), fullData()).andExpect(status().isOk());
        update(member, member.getEmail(), fullData()).andExpect(status().isOk());

        update(admin, admin.getEmail(), "{\"registerName\":\"" + registerName.toUpperCase()
                + "\",\"resigned\":false,\"deceased\":false,\"disciplined\":false}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(169));
    }

    @Test
    void inactiveCity_isRefusedUnlessTheMemberAlreadyHasIt() throws Exception {
        update(member, member.getEmail(), fullData()).andExpect(status().isOk());
        entityManager.find(City.class, convent.getId()).setActive(false);
        forget();

        update(member, member.getEmail(), fullData()).andExpect(status().isOk());
        update(admin, admin.getEmail(), "{\"conventCityId\":" + convent.getId()
                + ",\"resigned\":false,\"deceased\":false,\"disciplined\":false}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(164));
    }

    @Test
    void list_showsTreasurerDataOnlyWithTheMembersPage() throws Exception {
        update(member, member.getEmail(), fullData()).andExpect(status().isOk());
        String path = "$[?(@.memberId == " + member.getId() + ")].treasurer.comment";

        send(get("/api/admin/members"), adminSession).andExpect(jsonPath(path).value("Helista"));
        send(get("/api/admin/members"), sessionWithPage(AdminPageEnum.MEMBERS)).andExpect(jsonPath(path).value("Helista"));
        String json = send(get("/api/admin/members"), sessionWithPage(AdminPageEnum.EVENTS))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"memberId\":" + member.getId()).doesNotContain("Helista", registerName);
    }

    @Test
    void list_tellsWhoIsFormerAlsoWithoutTheMembersPage() throws Exception {
        String path = "$[?(@.memberId == " + member.getId() + ")].former";
        MockHttpSession claimsSession = sessionWithPage(AdminPageEnum.CLAIMS);
        send(get("/api/admin/members"), claimsSession).andExpect(jsonPath(path).value(false));

        update(member, member.getEmail(), "{\"resigned\":true,\"deceased\":false,\"disciplined\":false}").andExpect(status().isOk());
        send(get("/api/admin/members"), claimsSession).andExpect(jsonPath(path).value(true));

        update(member, member.getEmail(), "{\"resigned\":false,\"deceased\":true,\"disciplined\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.former").value(true));
        send(get("/api/admin/members"), claimsSession).andExpect(jsonPath(path).value(true));
    }

    // ---- helpers ----

    private String fullData() {
        return "{\"registerName\":\" " + registerName + " \",\"mainUnit\":\"ACTIVE\",\"conventCityId\":" + convent.getId()
                + ",\"residenceCityId\":" + residence.getId() + ",\"resigned\":true,\"resignedOn\":\"2030-01-02\","
                + "\"deceased\":false,\"duesExemptUntil\":\"2030-06-15\",\"repartExemptUntil\":\"9999-12-31\","
                + "\"agreement\":\"Maksab osadena\",\"comment\":\"Helista\",\"disciplined\":true}";
    }

    // treasurer = null: left out of the request
    private ResultActions update(Member target, String email, String treasurer) throws Exception {
        Member current = reload(target);
        return sendJson(put("/api/admin/members/" + target.getId()), "{\"displayName\":\"Nimi\",\"email\":"
                + (email == null ? "null" : "\"" + email + "\"") + ",\"role\":\"" + current.getRole()
                + "\",\"active\":true,\"version\":" + current.getVersion() + ",\"levelId\":"
                + current.getLevel().getId() + (treasurer == null ? "" : ",\"treasurer\":" + treasurer) + "}");
    }

    private void removeEmail(Member someone) {
        entityManager.find(Member.class, someone.getId()).setEmail(null);
        forget();
    }

    private MockHttpSession sessionWithPage(AdminPageEnum page) throws Exception {
        Member holder = testSessions.createMember(MemberRoleEnum.MEMBER);
        entityManager.flush();
        Long roleId = ((Number) entityManager.createNativeQuery("insert into role (name) values (:name) returning id")
                .setParameter("name", "Roll " + UUID.randomUUID()).getSingleResult()).longValue();
        entityManager.createNativeQuery("insert into role_permission (role_id, page, level) values (:id, :page, 'VIEW')")
                .setParameter("id", roleId).setParameter("page", page.name()).executeUpdate();
        entityManager.persist(new MemberRole(holder.getId(), roleId));
        MockHttpSession session = testSessions.passwordSession(holder);
        forget();
        return session;
    }

    private List<PasswordToken> openLinks(Member someone) {
        return entityManager.createQuery("select t from PasswordToken t where t.member.id = :id and t.usedAt is null", PasswordToken.class)
                .setParameter("id", someone.getId()).getResultList();
    }

    private String lastLogDetails(Member someone) {
        return (String) entityManager.createNativeQuery("select details from audit_log where target_type = 'MEMBER' "
                        + "and target_id = :id order by id desc limit 1")
                .setParameter("id", someone.getId()).getSingleResult();
    }

    private Member reload(Member someone) {
        forget();
        return entityManager.find(Member.class, someone.getId());
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body), adminSession);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(session));
        forget();
        return result;
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
