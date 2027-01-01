package ee.revkassa.controller.admin.repart;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.MainUnitEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.service.ClaimData;
import ee.revkassa.service.ClaimService;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B62: dividing a shared cost between the members living in a city (docs/LAEKURI-TABEL.md 8), through the real security
 * chain and PostgreSQL. In a new city, so the list has only this test's members.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class AdminRepartFlowTest {

    private static final LocalDate DATE = LocalDate.of(2099, 3, 1);
    private static final String REPARTS = "/api/admin/reparts";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private ClaimService claimService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private Clock clock;

    private Member admin;
    private MockHttpSession adminSession;
    private City city;
    private City elsewhere;
    private MembershipLevel whole;
    private MembershipLevel half;

    @BeforeEach
    void createCities() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        city = createCity();
        elsewhere = createCity();
        whole = level(100);
        half = level(50);
    }

    @AfterEach
    void booksAddUp() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    // ---- the list ----

    @Test
    void preview_followsTheTreasurersTable() throws Exception {
        member("Tavaline", member -> {
        });
        member("Lihtliige", member -> member.setLevel(entityManager.find(MembershipLevel.class, half.getId())));
        member("Klubi lihtliige", member -> {
            member.setLevel(entityManager.find(MembershipLevel.class, half.getId()));
            member.setFlatFeeClub(true);
        });
        member("Suletud konto", member -> member.setActive(false));

        preview(1001, DATE).andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").isNotEmpty())
                .andExpect(jsonPath("$.date").value("2099-03-01"))
                .andExpect(jsonPath("$.dueDate").value("2099-03-22"))
                .andExpect(jsonPath("$.withoutResidenceCount").value(0))
                .andExpect(jsonPath("$.rows[*].memberName", contains("Klubi lihtliige", "Lihtliige", "Suletud konto", "Tavaline")))
                .andExpect(jsonPath("$.rows[*].sharePercent", contains(0, 50, 100, 100)))
                // Half a cent goes up
                .andExpect(jsonPath("$.rows[*].amountCents", contains(0, 501, 1001, 1001)))
                .andExpect(jsonPath("$.rows[*].description", contains("Repart (30 klubi)", "Repart", "Repart", "Repart")))
                .andExpect(jsonPath("$.rows[2].active").value(false));
        assertThat(claims()).isEmpty();
    }

    @Test
    void preview_leavesOutThoseWhoDoNotTakePart() throws Exception {
        MembershipLevel none = level(null);
        member("Vilistlane", member -> member.setMainUnit(MainUnitEnum.ALUMNI));
        member("Tasemeta osata", member -> member.setLevel(entityManager.find(MembershipLevel.class, none.getId())));
        member("Välja arvatud", member -> member.setResigned(true));
        member("Surnud", member -> member.setDeceased(true));
        member("Juhtsitud", member -> member.setDisciplined(true));
        member("Tähtajatu vabastus", member -> member.setRepartExemptUntil(Member.UNLIMITED));
        member("Viimane päev", member -> member.setRepartExemptUntil(DATE));
        member("Eile lõppenud", member -> member.setRepartExemptUntil(DATE.minusDays(1)));
        member("Liikmemaksust vabastatud", member -> member.setDuesExemptUntil(Member.UNLIMITED));

        preview(1000, DATE).andExpect(jsonPath("$.rows[*].memberName", contains("Eile lõppenud", "Liikmemaksust vabastatud")));
    }

    // The convent and home city do not matter, and someone whose residence is not known is counted for the treasurer to check
    @Test
    void preview_goesByWhereTheMemberLives() throws Exception {
        member("Siin elav teise konvendi liige", member -> {
            member.setHomeCity(entityManager.find(City.class, elsewhere.getId()));
            member.setConventCity(entityManager.find(City.class, elsewhere.getId()));
        });
        member("Mujal elav konvendi liige", member -> {
            member.setConventCity(entityManager.find(City.class, city.getId()));
            member.setResidenceCity(entityManager.find(City.class, elsewhere.getId()));
        });
        member("Elukohata", member -> member.setResidenceCity(null));
        member("Elukohata vilistlane", member -> {
            member.setResidenceCity(null);
            member.setMainUnit(MainUnitEnum.ALUMNI);
        });

        preview(1000, DATE).andExpect(jsonPath("$.rows[*].memberName", contains("Siin elav teise konvendi liige")))
                .andExpect(jsonPath("$.withoutResidenceCount").value(1));
        send(in(get(REPARTS + "/preview"), elsewhere).param("amountCents", "1000").param("description", "Repart").param("date", DATE.toString()))
                .andExpect(jsonPath("$.rows[*].memberName", contains("Mujal elav konvendi liige")))
                .andExpect(jsonPath("$.withoutResidenceCount").value(0));
    }

    @Test
    void preview_withoutDate_isForToday() throws Exception {
        send(in(get(REPARTS + "/preview")).param("amountCents", "1000").param("description", "Repart"))
                .andExpect(jsonPath("$.date").value(LocalDate.now(clock).toString()));
    }

    @ParameterizedTest
    @CsvSource({"0,Repart,2099-03-01", "-5,Repart,2099-03-01", "kümme,Repart,2099-03-01", "1000,' ',2099-03-01", "1000,Repart,01.03.2099"})
    void preview_wrongInput_returns400(String amountCents, String description, String date) throws Exception {
        send(in(get(REPARTS + "/preview")).param("amountCents", amountCents).param("description", description).param("date", date))
                .andExpect(status().isBadRequest());
    }

    // ---- adding ----

    @Test
    void add_makesClaimsAsTheTreasurerLeftTheList() throws Exception {
        Member first = member("Aare", member -> {
        });
        Member club = member("Bert", member -> member.setFlatFeeClub(true));
        Member guest = member("Mujalt", member -> member.setResidenceCity(null));
        String batchId = newBatchId();

        // Changed amount and text, one member twice, and one who was not on the list
        add(batchId, row(club, 0, "Repart (30 klubi)"), row(first, 1234, " Repart muudetud "), row(first, 1000, "Repart (+kaaslane)"),
                row(guest, 1000, "Repart")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.batchId").value(batchId))
                .andExpect(jsonPath("$.addedCount").value(4))
                .andExpect(jsonPath("$.totalCents").value(3234))
                .andExpect(jsonPath("$.source").value(todaysSource()));

        assertThat(claims()).extracting(claim -> claim.getMember().getId(), Claim::getAmountCents, Claim::getDescription).containsExactly(
                tuple(club.getId(), 0L, "Repart (30 klubi)"), tuple(first.getId(), 1234L, "Repart muudetud"),
                tuple(first.getId(), 1000L, "Repart (+kaaslane)"), tuple(guest.getId(), 1000L, "Repart"));
        assertThat(claims()).allSatisfy(claim -> {
            assertThat(claim.getType()).isEqualTo(ClaimTypeEnum.REPART);
            assertThat(claim.getBatchId()).hasToString(batchId);
            assertThat(claim.getClaimDate()).isEqualTo(DATE);
            assertThat(claim.getDueDate()).isEqualTo(DATE.plusDays(21));
            assertThat(claim.getSource()).isEqualTo(todaysSource());
            assertThat(claim.getCreatedBy().getId()).isEqualTo(admin.getId());
        });
        assertThat(balanceOf(first)).isEqualTo(-2234);
        assertThat(balanceOf(club)).isZero();
    }

    @Test
    void add_sameListTwice_isRefused() throws Exception {
        Member member = member("Aare", any -> {
        });
        String batchId = newBatchId();
        add(batchId, row(member, 1000, "Repart")).andExpect(status().isCreated());

        assertError(add(batchId, row(member, 1000, "Repart")), 409, 182);

        assertThat(claims()).hasSize(1);
        add(newBatchId(), row(member, 1000, "Repart")).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"date\":\"2099-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":1,\"description\":\"R\"}]}",
            "{\"batchId\":\"%s\",\"rows\":[{\"memberId\":1,\"amountCents\":1,\"description\":\"R\"}]}",
            "{\"batchId\":\"%s\",\"date\":\"2099-03-01\",\"rows\":[]}", "{\"batchId\":\"%s\",\"date\":\"2099-03-01\",\"rows\":[null]}",
            "{\"batchId\":\"%s\",\"date\":\"0209-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":1,\"description\":\"R\"}]}",
            "{\"batchId\":\"%s\",\"date\":\"2099-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":-1,\"description\":\"R\"}]}",
            "{\"batchId\":\"%s\",\"date\":\"2099-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":1,\"description\":\" \"}]}"})
    void add_wrongInput_returns400(String body) throws Exception {
        assertError(sendJson(in(post(REPARTS)), body.replace("%s", newBatchId())), 400, 103);
    }

    @Test
    void add_unknownMember_returns404() throws Exception {
        assertError(sendJson(in(post(REPARTS)), body(newBatchId(), "{\"memberId\":999999999,\"amountCents\":1,\"description\":\"R\"}")), 404, 101);
    }

    // ---- taking back ----

    @Test
    void takenBack_deletesAllOfIt_andNothingElse() throws Exception {
        Member member = member("Aare", any -> {
        });
        Member club = member("Bert", any -> any.setFlatFeeClub(true));
        String batchId = newBatchId();
        add(newBatchId(), row(member, 300, "Teine repart")).andExpect(status().isCreated());
        add(batchId, row(member, 1000, "Repart"), row(member, 500, "Repart (+kaaslane)"), row(club, 0, "Repart (30 klubi)"))
                .andExpect(status().isCreated());
        // One already deleted by hand, one changed since
        Claim deleted = claims().get(2);
        claimService.deleteClaim(deleted.getId(), deleted.getVersion(), admin.getId());
        Claim changed = claims().get(1);
        claimService.updateClaim(changed.getId(), changed.getVersion(), new ClaimData(member.getId(), city.getId(), 900, "Parandatud", DATE, null, null,
                null, null), admin.getId());
        forget();

        takeBack(batchId, adminSession).andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedCount").value(2)).andExpect(jsonPath("$.totalCents").value(900));

        assertThat(claims()).extracting(Claim::getDescription).containsExactly("Teine repart");
        assertThat(balanceOf(member)).isEqualTo(-300);
        assertError(takeBack(batchId, adminSession), 404, 101);
        // The corrected list may be added again
        add(batchId, row(member, 800, "Repart")).andExpect(status().isCreated());
        assertThat(balanceOf(member)).isEqualTo(-1100);
    }

    @Test
    void takeBack_onlyReparts() throws Exception {
        Member member = member("Aare", any -> {
        });
        UUID batchId = UUID.randomUUID();
        claimService.addClaim(new ClaimData(member.getId(), city.getId(), 1500, "Liikmemaks", DATE, null, null, null, null), ClaimTypeEnum.DUES, batchId,
                admin.getId());
        forget();

        assertError(takeBack(batchId.toString(), adminSession), 404, 101);
        assertError(add(batchId.toString(), row(member, 1000, "Repart")), 409, 182);
        assertError(takeBack("1", adminSession), 400, 104);
    }

    // ---- rights ----

    @Test
    void viewRight_showsButChangesNothing() throws Exception {
        Member member = member("Aare", any -> {
        });
        MockHttpSession viewer = treasurerSession(city, PermissionLevelEnum.VIEW);
        String batchId = newBatchId();
        add(batchId, row(member, 1000, "Repart")).andExpect(status().isCreated());

        send(in(get(REPARTS + "/preview")).param("amountCents", "1000").param("description", "Repart"), viewer).andExpect(status().isOk());
        assertError(send(in(post(REPARTS)).contentType(MediaType.APPLICATION_JSON).content(body(newBatchId(), row(member, 1, "R"))), viewer), 403, 167);
        assertError(takeBack(batchId, viewer), 403, 167);
        takeBack(batchId, treasurerSession(city, PermissionLevelEnum.EDIT)).andExpect(status().isOk());
    }

    // Naming one's own city does not open another city's repart, also when only one claim of it was moved there
    @Test
    void takeBack_needsTheRightInTheClaimsCities() throws Exception {
        Member member = member("Aare", any -> {
        });
        String batchId = newBatchId();
        add(batchId, row(member, 1000, "Repart"), row(member, 500, "Repart")).andExpect(status().isCreated());
        MockHttpSession other = treasurerSession(elsewhere, PermissionLevelEnum.EDIT);
        assertError(send(in(delete(REPARTS + "/" + batchId), elsewhere), other), 403, 167);

        Claim moved = claims().getLast();
        claimService.updateClaim(moved.getId(), moved.getVersion(), new ClaimData(member.getId(), elsewhere.getId(), 500, "Repart", DATE, null, null, null,
                null), admin.getId());
        forget();

        assertError(takeBack(batchId, treasurerSession(city, PermissionLevelEnum.EDIT)), 403, 167);
        assertThat(claims()).hasSize(1);
        takeBack(batchId, adminSession).andExpect(jsonPath("$.deletedCount").value(2));
    }

    // ---- helpers ----

    private ResultActions preview(long amountCents, LocalDate date) throws Exception {
        return send(in(get(REPARTS + "/preview")).param("amountCents", String.valueOf(amountCents)).param("description", " Repart ")
                .param("date", date.toString()));
    }

    private String newBatchId() {
        return UUID.randomUUID().toString();
    }

    private ResultActions add(String batchId, String... rows) throws Exception {
        return sendJson(in(post(REPARTS)), body(batchId, rows));
    }

    private ResultActions takeBack(String batchId, MockHttpSession session) throws Exception {
        return send(in(delete(REPARTS + "/" + batchId)), session);
    }

    private static String body(String batchId, String... rows) {
        return "{\"batchId\":\"" + batchId + "\",\"date\":\"" + DATE + "\",\"rows\":[" + String.join(",", rows) + "]}";
    }

    private static String row(Member member, long amountCents, String description) {
        return "{\"memberId\":" + member.getId() + ",\"amountCents\":" + amountCents + ",\"description\":\"" + description + "\"}";
    }

    // Through the API, so the city gets everything a new city gets
    private City createCity() throws Exception {
        String json = bodyOf(sendJson(post("/api/admin/cities"), "{\"name\":\"Repardilinn " + UUID.randomUUID() + "\"}"));
        return entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
    }

    private String todaysSource() {
        return "Lisatud " + LocalDate.now(clock).format(DateTimeFormatter.ofPattern("dd.MM"));
    }

    private List<Claim> claims() {
        return entityManager.createQuery("select c from Claim c join fetch c.member where c.city.id = :id and c.deletedAt is null order by c.position",
                Claim.class).setParameter("id", city.getId()).getResultList();
    }

    private long balanceOf(Member member) {
        return TestData.balanceOf(entityManager, member);
    }

    // Lives in the new city and belongs to it, with a whole share
    private Member member(String name, Consumer<Member> change) {
        Member created = testSessions.createMember(MemberRoleEnum.MEMBER);
        change(created, member -> {
            member.setDisplayName(name);
            member.setHomeCity(entityManager.find(City.class, city.getId()));
            member.setResidenceCity(entityManager.find(City.class, city.getId()));
            member.setLevel(entityManager.find(MembershipLevel.class, whole.getId()));
            change.accept(member);
        });
        return created;
    }

    private void change(Member of, Consumer<Member> change) {
        entityManager.flush();
        change.accept(entityManager.find(Member.class, of.getId()));
        forget();
    }

    private MembershipLevel level(Integer repartPercent) {
        MembershipLevel level = new MembershipLevel();
        level.setName("Reparditase " + UUID.randomUUID());
        level.setSortOrder(100);
        level.setActive(true);
        level.setPaysDues(false);
        level.setRepartPercent(repartPercent);
        level.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(level);
        return level;
    }

    private MockHttpSession treasurerSession(City of, PermissionLevelEnum permissionLevel) throws Exception {
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        MockHttpSession session = testSessions.passwordSession(treasurer);
        Role role = new Role();
        role.setName("Laekur " + UUID.randomUUID());
        role.setCity(entityManager.find(City.class, of.getId()));
        role.getPermissions().put(AdminPageEnum.CLAIMS, permissionLevel);
        role.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(role);
        entityManager.persist(new MemberRole(treasurer.getId(), role.getId()));
        forget();
        return session;
    }

    private MockHttpServletRequestBuilder in(MockHttpServletRequestBuilder request) {
        return in(request, city);
    }

    private static MockHttpServletRequestBuilder in(MockHttpServletRequestBuilder request, City of) {
        return request.param("cityId", String.valueOf(of.getId()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return send(request, adminSession);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(session));
        forget();
        return result;
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body));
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
