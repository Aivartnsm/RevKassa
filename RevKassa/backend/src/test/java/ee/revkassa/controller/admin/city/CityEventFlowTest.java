package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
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
 * B52e: every city has its own events on the admin pages, while members see and can join every city's published
 * events. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class CityEventFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private Clock clock;

    private MockHttpSession adminSession;
    private City home;
    private City other;
    private Member homeMember;
    private Member otherMember;

    // Two members on the same level, one in each city; the other city is new, so it has no events
    @BeforeEach
    void createTwoCitiesWithAMemberEach() throws Exception {
        adminSession = testSessions.passwordSession(testSessions.createMember(MemberRoleEnum.ADMIN));
        homeMember = testSessions.createMember(MemberRoleEnum.MEMBER);
        otherMember = testSessions.createMember(MemberRoleEnum.MEMBER);
        home = homeMember.getHomeCity();
        other = createCityAsAdmin();
        moveTo(other, otherMember);
    }

    // ---- admin ----

    @Test
    void createdEvent_belongsToTheGivenCityAndIsListedOnlyThere() throws Exception {
        long homeEvent = createEvent(home, false);
        long otherEvent = createEvent(other, false);

        assertThat(idsIn(in(other, get("/api/admin/events")), "$[*].eventId")).containsExactly((int) otherEvent);
        assertThat(idsIn(in(home, get("/api/admin/events")), "$[*].eventId"))
                .contains((int) homeEvent).doesNotContain((int) otherEvent);
        send(get("/api/admin/events/" + otherEvent))
                .andExpect(jsonPath("$.cityId").value(other.getId()))
                .andExpect(jsonPath("$.cityName").value(other.getName()));
    }

    @Test
    void createWithoutCity_usesTheFirstActiveCity() throws Exception {
        String json = bodyOf(sendJson(post("/api/admin/events"), eventBody(false)).andExpect(status().isCreated()));

        int eventId = JsonPath.read(json, "$.eventId");
        assertThat(idsIn(get("/api/admin/events"), "$[*].eventId")).contains(eventId);
        assertThat(idsIn(in(other, get("/api/admin/events")), "$[*].eventId")).isEmpty();
    }

    @Test
    void dashboard_showsOnlyTheCitysUpcomingEvents() throws Exception {
        createEvent(home, false);
        long otherEvent = createEvent(other, false);

        assertThat(idsIn(in(other, get("/api/admin/dashboard")), "$.upcomingEvents[*].eventId"))
                .containsExactly((int) otherEvent);
        assertThat(idsIn(in(home, get("/api/admin/dashboard")), "$.upcomingEvents[*].eventId"))
                .isNotEmpty().doesNotContain((int) otherEvent);
    }

    @Test
    void update_withAnotherCityInTheRequest_keepsTheEventsOwnCity() throws Exception {
        long eventId = createEvent(other, false);

        sendJson(in(home, put("/api/admin/events/" + eventId)), "{\"name\":\"Uus nimi\",\"startsAt\":\"" + startsAt()
                + "\",\"signupOpen\":false,\"version\":0}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Uus nimi"))
                .andExpect(jsonPath("$.cityId").value(other.getId()));
    }

    @Test
    void everyKindOfEventChange_isLoggedInTheEventsCity() throws Exception {
        long eventId = createEvent(other, false);
        assertLastLogIn(other, "EVENT_CREATED");

        sendJson(post("/api/admin/events/" + eventId + "/budget-lines"),
                "{\"category\":\"FOOD\",\"description\":\"Pitsa\",\"plannedCents\":1000}").andExpect(status().is2xxSuccessful());
        assertLastLogIn(other, "EVENT_BUDGET_LINE_ADDED");
        publishWithSignup(eventId);
        addParticipant(eventId, homeMember);
        assertLastLogIn(other, "EVENT_PARTICIPANTS_ADDED");
        signUp(eventId, otherMember).andExpect(status().isOk());
        assertLastLogIn(other, "EVENT_SIGNED_UP");
    }

    @Test
    void unknownCity_returns404() throws Exception {
        String unknown = String.valueOf(Long.MAX_VALUE);

        send(get("/api/admin/events").param("cityId", unknown))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value(101));
        sendJson(post("/api/admin/events").param("cityId", unknown), eventBody(false))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value(101));
    }

    // ---- mandatory levels ----

    @Test
    void mandatoryLevel_addsOnlyMembersOfTheEventsCity() throws Exception {
        long eventId = createEvent(other, true);
        send(get("/api/admin/events/" + eventId)).andExpect(jsonPath("$.missingMandatoryCount").value(1));

        String published = bodyOf(send(post("/api/admin/events/" + eventId + "/publish")).andExpect(status().isOk()));

        assertThat(JsonPath.<List<Integer>>read(published, "$.participants[*].memberId")).containsExactly(id(otherMember));
        assertThat(mandatoryFor(homeMember, eventId)).containsExactly(false);
        assertThat(mandatoryFor(otherMember, eventId)).containsExactly(true);
    }

    @Test
    void mandatoryLevel_anotherCitysMemberCanStillBeAdded() throws Exception {
        long eventId = createEvent(other, true);
        publishWithSignup(eventId);

        String json = bodyOf(addParticipant(eventId, homeMember));

        assertThat(JsonPath.<List<Integer>>read(json, "$.event.participants[*].memberId"))
                .containsExactlyInAnyOrder(id(homeMember), id(otherMember));
    }

    // ---- members ----

    @Test
    void member_seesEveryCitysPublishedEventsWithTheCityName() throws Exception {
        long homeEvent = createEvent(home, false);
        long otherEvent = createEvent(other, false);
        long otherDraft = createEvent(other, false);
        publishWithSignup(homeEvent);
        publishWithSignup(otherEvent);

        String events = eventsOf(homeMember);

        assertThat(cityNameOf(events, homeEvent)).containsExactly(home.getName());
        assertThat(cityNameOf(events, otherEvent)).containsExactly(other.getName());
        assertThat(cityNameOf(events, otherDraft)).isEmpty();
    }

    @Test
    void member_signsUpInAnotherCityWithTheirOwnLevelsFee() throws Exception {
        long eventId = createEvent(other, false);
        sendJson(put("/api/admin/events/" + eventId + "/fees"), "{\"periods\":[{\"validFrom\":null,\"fees\":[{\"levelId\":"
                + homeMember.getLevel().getId() + ",\"amountCents\":1500}]}],\"version\":0}").andExpect(status().isOk());
        publishWithSignup(eventId);

        signUp(eventId, homeMember)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signedUp").value(true))
                .andExpect(jsonPath("$.feeCents").value(1500))
                .andExpect(jsonPath("$.cityName").value(other.getName()));
    }

    @Test
    void member_stillSeesAClosedEventOfAnotherCityTheyTookPartIn() throws Exception {
        long eventId = createEvent(other, false);
        publishWithSignup(eventId);
        signUp(eventId, homeMember).andExpect(status().isOk());

        send(post("/api/admin/events/" + eventId + "/close")).andExpect(status().isOk());

        assertThat(cityNameOf(eventsOf(homeMember), eventId)).containsExactly(other.getName());
        assertThat(cityNameOf(eventsOf(otherMember), eventId)).isEmpty();
    }

    // ---- helpers ----

    // Through the API, so the city gets everything a new city gets
    private City createCityAsAdmin() throws Exception {
        String json = bodyOf(sendJson(post("/api/admin/cities"), "{\"name\":\"Tartu " + UUID.randomUUID() + "\"}")
                .andExpect(status().isCreated()));
        return entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
    }

    private void moveTo(City city, Member member) {
        entityManager.find(Member.class, member.getId()).setHomeCity(entityManager.find(City.class, city.getId()));
        forget();
    }

    // Tomorrow, so it comes before the dev data's upcoming events
    private OffsetDateTime startsAt() {
        return OffsetDateTime.now(clock).plusDays(1);
    }

    private String eventBody(boolean mandatory) {
        String levels = mandatory ? homeMember.getLevel().getId().toString() : "";
        return "{\"name\":\"Pidu\",\"startsAt\":\"" + startsAt() + "\",\"mandatoryLevelIds\":[" + levels + "]}";
    }

    private long createEvent(City city, boolean mandatory) throws Exception {
        String json = bodyOf(sendJson(in(city, post("/api/admin/events")), eventBody(mandatory)).andExpect(status().isCreated()));
        return ((Number) JsonPath.read(json, "$.eventId")).longValue();
    }

    private void publishWithSignup(long eventId) throws Exception {
        String json = bodyOf(send(post("/api/admin/events/" + eventId + "/publish")).andExpect(status().isOk()));
        sendJson(put("/api/admin/events/" + eventId), "{\"name\":\"Pidu\",\"startsAt\":\"" + startsAt()
                + "\",\"signupOpen\":true,\"version\":" + JsonPath.read(json, "$.version") + "}").andExpect(status().isOk());
    }

    private ResultActions addParticipant(long eventId, Member member) throws Exception {
        return sendJson(post("/api/admin/events/" + eventId + "/participants"), "{\"memberIds\":[" + member.getId() + "]}")
                .andExpect(status().isOk());
    }

    private ResultActions signUp(long eventId, Member member) throws Exception {
        ResultActions result = mockMvc.perform(post("/api/events/" + eventId + "/signup").with(csrf())
                .session(testSessions.passwordSession(member)));
        forget();
        return result;
    }

    private String eventsOf(Member member) throws Exception {
        String json = bodyOf(mockMvc.perform(get("/api/events").session(testSessions.passwordSession(member)))
                .andExpect(status().isOk()));
        forget();
        return json;
    }

    private static List<String> cityNameOf(String events, long eventId) {
        return JsonPath.read(events, "$[?(@.eventId == " + eventId + ")].cityName");
    }

    private List<Boolean> mandatoryFor(Member member, long eventId) throws Exception {
        return JsonPath.read(eventsOf(member), "$[?(@.eventId == " + eventId + ")].mandatory");
    }

    private void assertLastLogIn(City city, String action) {
        AuditLog entry = lastLogEntry();
        assertThat(entry.getAction().name()).isEqualTo(action);
        assertThat(entry.getCity().getId()).isEqualTo(city.getId());
    }

    private AuditLog lastLogEntry() {
        return entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(1).getSingleResult();
    }

    private static int id(Member member) {
        return Math.toIntExact(member.getId());
    }

    private static MockHttpServletRequestBuilder in(City city, MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
    }

    private List<Integer> idsIn(MockHttpServletRequestBuilder request, String path) throws Exception {
        return JsonPath.read(bodyOf(send(request).andExpect(status().isOk())), path);
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(adminSession));
        forget();
        return result;
    }

    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
