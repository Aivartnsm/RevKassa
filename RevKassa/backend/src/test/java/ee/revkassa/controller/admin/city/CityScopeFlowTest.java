package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.infrastructure.security.PinService;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.trusteddevice.TrustedDevice;
import ee.revkassa.service.CityResolver;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.Organisations;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B52a: which city a request works in (admin cityId, a member's tablet or chosen city), bar tablets and organisation
 * details per city, and the member's list of cities. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class CityScopeFlowTest {

    private static final String IBAN = "EE382200221020145685";
    private static final String OTHER_IBAN = "EE471000001020145685";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private CityResolver cityResolver;
    @Autowired
    private DeviceService deviceService;
    @Autowired
    private PinService pinService;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;
    private City otherCity;
    private String suffix;

    @BeforeEach
    void createAdminAndCity() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        suffix = " " + UUID.randomUUID().toString().substring(0, 8);
        otherCity = cityWithOrganisation("Tartu" + suffix);
        forget();
    }

    // ---- organisation details per city ----

    @Test
    void organisation_eachCityHasItsOwnDetails() throws Exception {
        setOrganisation(firstCityId(), "MTÜ Esimene", IBAN);

        saveOrganisation(otherCity.getId(), "MTÜ Teine", OTHER_IBAN, versionOf(otherCity.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iban").value(OTHER_IBAN));

        send(get("/api/admin/organisation").param("cityId", String.valueOf(firstCityId())), adminSession)
                .andExpect(jsonPath("$.name").value("MTÜ Esimene"))
                .andExpect(jsonPath("$.iban").value(IBAN));
        send(get("/api/admin/organisation").param("cityId", String.valueOf(otherCity.getId())), adminSession)
                .andExpect(jsonPath("$.name").value("MTÜ Teine"))
                .andExpect(jsonPath("$.iban").value(OTHER_IBAN));
    }

    @Test
    void organisation_withoutCity_isTheFirstActiveCitys() throws Exception {
        setOrganisation(firstCityId(), "MTÜ Esimene", IBAN);

        send(get("/api/admin/organisation"), adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("MTÜ Esimene"));
    }

    @Test
    void organisation_unknownCity_returns404() throws Exception {
        send(get("/api/admin/organisation").param("cityId", String.valueOf(Long.MAX_VALUE)), adminSession)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));
    }

    @Test
    void organisation_inactiveCity_staysReadableToAdmins() throws Exception {
        entityManager.find(City.class, otherCity.getId()).setActive(false);
        forget();

        send(get("/api/admin/organisation").param("cityId", String.valueOf(otherCity.getId())), adminSession)
                .andExpect(status().isOk());
    }

    @Test
    void organisation_updateIsLoggedWithItsCity() throws Exception {
        saveOrganisation(otherCity.getId(), "MTÜ Teine", OTHER_IBAN, versionOf(otherCity.getId()))
                .andExpect(status().isOk());

        assertThat(lastLogEntry().getCity().getId()).isEqualTo(otherCity.getId());
    }

    @Test
    void newCity_getsAnEmptyOrganisationRow() throws Exception {
        String json = sendJson(post("/api/admin/cities"), adminSession, "{\"name\":\"Pärnu" + suffix + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long cityId = ((Number) JsonPath.read(json, "$.cityId")).longValue();

        send(get("/api/admin/organisation").param("cityId", String.valueOf(cityId)), adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").doesNotExist())
                .andExpect(jsonPath("$.iban").doesNotExist());
    }

    // ---- bar tablets per city ----

    @Test
    void registerDevice_getsTheGivenCity() throws Exception {
        sendJson(post("/api/admin/devices").param("cityId", String.valueOf(otherCity.getId())), adminSession,
                "{\"name\":\"Tartu tahvel\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cityId").value(Math.toIntExact(otherCity.getId())))
                .andExpect(jsonPath("$.cityName").value(otherCity.getName()));
    }

    @Test
    void registerDevice_inInactiveCity_returns403() throws Exception {
        entityManager.find(City.class, otherCity.getId()).setActive(false);
        forget();

        sendJson(post("/api/admin/devices").param("cityId", String.valueOf(otherCity.getId())), adminSession,
                "{\"name\":\"Suletud tahvel\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(164));
    }

    @Test
    void devices_listsOnlyThatCitys() throws Exception {
        TrustedDevice inOther = testData.trustedDevice("Tartu tahvel", "hash-" + UUID.randomUUID(), admin,
                entityManager.find(City.class, otherCity.getId()));
        TrustedDevice inFirst = testData.trustedDevice("Tallinna tahvel", "hash-" + UUID.randomUUID(), admin);
        forget();

        String json = send(get("/api/admin/devices").param("cityId", String.valueOf(otherCity.getId())), adminSession)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<Integer> ids = JsonPath.read(json, "$[*].id");
        assertThat(ids).contains(Math.toIntExact(inOther.getId())).doesNotContain(Math.toIntExact(inFirst.getId()));
    }

    // ---- the member's city ----

    @Test
    void cities_listsOnlyActiveCitiesForAnyMember() throws Exception {
        City closed = testData.city("Suletud" + suffix, false);
        forget();

        String json = send(get("/api/cities"), testSessions.memberSession())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<String> names = JsonPath.read(json, "$[*].name");
        assertThat(names).contains(otherCity.getName()).doesNotContain(closed.getName());
    }

    @Test
    void cities_withoutSession_returns401() throws Exception {
        mockMvc.perform(get("/api/cities")).andExpect(status().isUnauthorized());
    }

    @Test
    void pinLogin_tellsTheTabletsCityAndTheHomeCity() throws Exception {
        String pin = pinService.generateUniquePin();
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        member.setPinHmac(pinService.hash(pin));
        String deviceToken = tabletIn(otherCity);

        mockMvc.perform(post("/api/auth/pin").with(csrf())
                        .cookie(new Cookie(DeviceService.DEVICE_COOKIE_NAME, deviceToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\":\"" + pin + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceCityId").value(Math.toIntExact(otherCity.getId())))
                .andExpect(jsonPath("$.homeCityId").value(Math.toIntExact(member.getHomeCity().getId())));
    }

    @Test
    void me_onAPhone_hasNoDeviceCity() throws Exception {
        send(get("/api/me"), testSessions.memberSession())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCityId").value(Math.toIntExact(firstCityId())))
                .andExpect(jsonPath("$.deviceCityId").doesNotExist());
    }

    @Test
    void me_onATablet_hasTheTabletsCity() throws Exception {
        String deviceToken = tabletIn(otherCity);

        send(get("/api/me").cookie(new Cookie(DeviceService.DEVICE_COOKIE_NAME, deviceToken)),
                testSessions.memberSession())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceCityId").value(Math.toIntExact(otherCity.getId())));
    }

    @Test
    void memberCity_onATablet_isTheTabletsWhateverIsAsked() {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        String deviceToken = tabletIn(otherCity);

        City city = cityResolver.getMemberCity(member, deviceToken, firstCityId());

        assertThat(city.getId()).isEqualTo(otherCity.getId());
    }

    @Test
    void memberCity_onAPhone_isTheChosenOne() {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);

        assertThat(cityResolver.getMemberCity(member, null, otherCity.getId()).getId()).isEqualTo(otherCity.getId());
    }

    @Test
    void memberCity_onAPhoneWithoutChoice_isTheHomeCity() {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);

        assertThat(cityResolver.getMemberCity(member, null, null).getId()).isEqualTo(member.getHomeCity().getId());
    }

    @Test
    void memberCity_revokedTabletCountsAsAPhone() {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        String deviceToken = "revoked-tablet-" + UUID.randomUUID();
        TrustedDevice device = testData.trustedDevice("Vana", deviceService.hash(deviceToken), admin,
                entityManager.find(City.class, otherCity.getId()));
        testData.revoke(device, admin);

        assertThat(cityResolver.getMemberCity(member, deviceToken, null).getId()).isEqualTo(member.getHomeCity().getId());
    }

    @Test
    void memberCity_inactiveChoice_isRefused() {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        City closed = testData.city("Suletud" + suffix, false);

        assertThatThrownBy(() -> cityResolver.getMemberCity(member, null, closed.getId()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void memberCity_unknownChoice_isNotFound() {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);

        assertThatThrownBy(() -> cityResolver.getMemberCity(member, null, Long.MAX_VALUE))
                .isInstanceOf(PrimaryKeyNotFoundException.class);
    }

    // ---- helpers ----

    private City cityWithOrganisation(String name) {
        City city = testData.city(name, true);
        Organisation organisation = new Organisation();
        organisation.setCity(city);
        entityManager.persist(organisation);
        entityManager.flush();
        return city;
    }

    private String tabletIn(City city) {
        String deviceToken = "city-tablet-" + UUID.randomUUID();
        testData.trustedDevice("Linna tahvel", deviceService.hash(deviceToken), admin,
                entityManager.find(City.class, city.getId()));
        forget();
        return deviceToken;
    }

    private void setOrganisation(long cityId, String name, String iban) {
        Organisation organisation = cityId == firstCityId()
                ? Organisations.ofFirstCity(entityManager) : organisationOf(cityId);
        organisation.setName(name);
        organisation.setIban(iban);
        forget();
    }

    private ResultActions saveOrganisation(long cityId, String name, String iban, long version) throws Exception {
        return sendJson(put("/api/admin/organisation").param("cityId", String.valueOf(cityId)), adminSession,
                "{\"name\":\"" + name + "\",\"iban\":\"" + iban + "\",\"version\":" + version + "}");
    }

    private Organisation organisationOf(long cityId) {
        return entityManager.createQuery("select o from Organisation o where o.city.id = :cityId", Organisation.class)
                .setParameter("cityId", cityId).getSingleResult();
    }

    private long versionOf(long cityId) {
        return organisationOf(cityId).getVersion();
    }

    private long firstCityId() {
        return entityManager.createQuery("select min(c.id) from City c where c.active = true", Long.class)
                .getSingleResult();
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
