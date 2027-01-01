package ee.revkassa.controller.admin.dues;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.service.AccountService;
import ee.revkassa.service.ClaimData;
import ee.revkassa.service.ClaimService;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B61: the list of membership fees and adding them as claims (docs/LAEKURI-TABEL.md 7), through the real security chain
 * and PostgreSQL. In a new city, so the list has only this test's members.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class AdminDuesFlowTest {

    private static final LocalDate DATE = LocalDate.of(2099, 3, 1);
    private static final String DUES = "/api/admin/dues";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private ClaimService claimService;
    @Autowired
    private AccountService accountService;
    @Autowired
    private ConfigurableApplicationContext applicationContext;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private Clock clock;

    private Member admin;
    private MockHttpSession adminSession;
    private City city;
    private MembershipLevel paying;
    private MembershipLevel free;

    @BeforeEach
    void createCity() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        // Through the API, so the city gets everything a new city gets
        String json = bodyOf(sendJson(post("/api/admin/cities"), "{\"name\":\"Maksulinn " + UUID.randomUUID() + "\"}"));
        city = entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
        paying = level(true);
        free = level(false);
    }

    @AfterEach
    void booksAddUp() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    // ---- the list ----

    @Test
    void list_followsTheTreasurersTable() throws Exception {
        member("Tavaline", member -> {
        });
        member("Klubi", member -> member.setFlatFeeClub(true));
        member("Juhtsitud", member -> {
            member.setDisciplined(true);
            member.setFlatFeeClub(true);
        });
        member("Vabastatud klubi", member -> {
            member.setDuesExemptUntil(LocalDate.of(9999, 12, 31));
            member.setFlatFeeClub(true);
        });

        list(DATE).andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2099-03-01"))
                .andExpect(jsonPath("$.dueDate").value("2099-03-22"))
                .andExpect(jsonPath("$.alreadyAddedCount").value(0))
                .andExpect(jsonPath("$.settings.duesCents").value(1500))
                .andExpect(jsonPath("$.settings.clubDuesCents").value(3000))
                .andExpect(jsonPath("$.rows[*].memberName", contains("Juhtsitud", "Klubi", "Tavaline", "Vabastatud klubi")))
                .andExpect(jsonPath("$.rows[*].amountCents", contains(0, 3000, 1500, 0)))
                .andExpect(jsonPath("$.rows[*].description", contains("Liikmemaks", "30 klubi liikmemaks", "Liikmemaks", "Liikmemaks")))
                .andExpect(jsonPath("$.rows[0].reason").value("DISCIPLINED"))
                .andExpect(jsonPath("$.rows[0].exemptUntil").value(nullValue()))
                .andExpect(jsonPath("$.rows[1].reason").value(nullValue()))
                .andExpect(jsonPath("$.rows[3].reason").value("EXEMPT"))
                .andExpect(jsonPath("$.rows[3].exemptUntil").value("9999-12-31"));
    }

    @Test
    void exemption_countsOnItsLastDay_andNotAfterIt() throws Exception {
        member("Viimane päev", member -> member.setDuesExemptUntil(DATE));
        member("Eile lõppenud", member -> member.setDuesExemptUntil(DATE.minusDays(1)));

        list(DATE).andExpect(jsonPath("$.rows[*].memberName", contains("Eile lõppenud", "Viimane päev")))
                .andExpect(jsonPath("$.rows[*].amountCents", contains(1500, 0)));
        list(DATE.plusDays(1)).andExpect(jsonPath("$.rows[*].amountCents", contains(1500, 1500)));
    }

    @Test
    void list_hasTheCitysPayingMembers_alsoWithAClosedAccount() throws Exception {
        member("Suletud konto", member -> member.setActive(false));
        member("Mittemaksev", member -> member.setLevel(entityManager.find(MembershipLevel.class, free.getId())));
        member("Välja arvatud", member -> member.setResigned(true));
        member("Surnud", member -> member.setDeceased(true));
        City elsewhere = testData.city("Mujal " + UUID.randomUUID(), true);
        member("Teise linna", member -> member.setHomeCity(elsewhere));

        list(DATE).andExpect(jsonPath("$.rows[*].memberName", contains("Suletud konto")))
                .andExpect(jsonPath("$.rows[0].active").value(false))
                .andExpect(jsonPath("$.rows[0].amountCents").value(1500));
    }

    @Test
    void list_isInRegisterNameOrder_andWithoutDateForTheFirstOfThisMonth() throws Exception {
        String suffix = UUID.randomUUID().toString();
        member("Aadu Viimane", member -> member.setRegisterName("Viimane, Aadu " + suffix));
        member("Tiit Esimene", member -> member.setRegisterName("Esimene, Tiit " + suffix));

        send(in(get(DUES))).andExpect(jsonPath("$.date").value(YearMonth.now(clock).atDay(1).toString()))
                .andExpect(jsonPath("$.rows[*].memberName", contains("Tiit Esimene", "Aadu Viimane")));
    }

    @Test
    void list_malformedDate_returns400() throws Exception {
        assertError(send(in(get(DUES)).param("date", "01.03.2099")), 400, 104);
    }

    // ---- adding ----

    @Test
    void add_makesClaimsInListOrder_withoutTheRowsLeftOut() throws Exception {
        Member second = member("Bert", member -> member.setFlatFeeClub(true));
        Member first = member("Aare", member -> {
        });
        Member leftOut = member("Cecil", member -> {
        });
        Member exempt = member("Dora", member -> member.setDisciplined(true));

        // Sent the other way round
        add(DATE, false, row(second, 3000), row(first, 1500))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addedCount").value(2))
                .andExpect(jsonPath("$.totalCents").value(4500))
                .andExpect(jsonPath("$.source").value(todaysSource()));

        List<Claim> claims = claims();
        assertThat(claims).extracting(claim -> claim.getMember().getId(), Claim::getAmountCents, Claim::getDescription)
                .containsExactly(tuple(first.getId(), 1500L, "Liikmemaks"), tuple(second.getId(), 3000L, "30 klubi liikmemaks"));
        assertThat(claims).allSatisfy(claim -> {
            assertThat(claim.getType()).isEqualTo(ClaimTypeEnum.DUES);
            assertThat(claim.getClaimDate()).isEqualTo(DATE);
            assertThat(claim.getDueDate()).isEqualTo(DATE.plusDays(21));
            assertThat(claim.getSource()).isEqualTo(todaysSource());
            assertThat(claim.getNote()).isNull();
            assertThat(claim.getCreatedBy().getId()).isEqualTo(admin.getId());
            assertThat(claim.getBatchId()).isNotNull().isEqualTo(claims.getFirst().getBatchId());
        });
        assertThat(balanceOf(first)).isEqualTo(-1500);
        assertThat(balanceOf(second)).isEqualTo(-3000);
        assertThat(balanceOf(leftOut)).isZero();
        assertThat(balanceOf(exempt)).isZero();
    }

    @Test
    void add_moreThan56Members_addsThemAll() throws Exception {
        List<Member> members = IntStream.range(0, 60).mapToObj(i -> member("Liige %02d".formatted(i), member -> {
        })).toList();

        add(DATE, false, members.stream().map(member -> row(member, 1500)).toArray(String[]::new))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addedCount").value(60));

        assertThat(claims()).hasSize(60);
    }

    @Test
    void add_changedAmount_addsNothing() throws Exception {
        Member first = member("Aare", member -> {
        });
        Member second = member("Bert", member -> {
        });
        change(second, member -> member.setFlatFeeClub(true));

        assertError(add(DATE, false, row(first, 1500), row(second, 1500)), 409, 173);

        assertThat(claims()).isEmpty();
    }

    @Test
    void add_memberWhoNoLongerPays_addsNothing() throws Exception {
        Member first = member("Aare", member -> {
        });
        Member second = member("Bert", member -> {
        });
        change(second, member -> member.setDisciplined(true));
        assertError(add(DATE, false, row(first, 1500), row(second, 1500)), 409, 173);

        change(second, member -> {
            member.setDisciplined(false);
            member.setResigned(true);
        });
        assertError(add(DATE, false, row(first, 1500), row(second, 1500)), 409, 173);

        assertThat(claims()).isEmpty();
    }

    @Test
    void add_memberOfAnotherCity_isRefused() throws Exception {
        assertError(add(DATE, false, row(admin, 1500)), 409, 173);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"date\":\"2099-03-01\",\"rows\":[]}", "{\"date\":\"2099-03-01\"}", "{\"date\":\"2099-03-01\",\"rows\":[null]}",
            "{\"rows\":[{\"memberId\":1,\"amountCents\":1500}]}", "{\"date\":\"2099-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":0}]}",
            "{\"date\":\"0209-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":1500}]}",
            "{\"date\":\"2099-03-01\",\"rows\":[{\"memberId\":1,\"amountCents\":1500},{\"memberId\":1,\"amountCents\":1500}]}"})
    void add_nothingOrWrongInput_returns400(String body) throws Exception {
        assertError(sendJson(in(post(DUES)), body), 400, 103);
    }

    // ---- the month already has fees ----

    @Test
    void secondAdding_needsAConfirmation() throws Exception {
        Member member = member("Aare", any -> {
        });
        Member newcomer = member("Uus", any -> {
        });
        add(DATE, false, row(member, 1500)).andExpect(status().isCreated());

        // Another day of the same month, and also for someone who has none yet
        list(DATE.plusDays(14)).andExpect(jsonPath("$.alreadyAddedCount").value(1))
                .andExpect(jsonPath("$.rows[*].alreadyAdded", contains(true, false)));
        assertError(add(DATE.plusDays(14), false, row(newcomer, 1500)), 409, 174);
        assertThat(claims()).hasSize(1);

        add(DATE, true, row(member, 1500), row(newcomer, 1500)).andExpect(status().isCreated());
        assertThat(claims()).hasSize(3);

        // The next month is free
        list(DATE.plusMonths(1)).andExpect(jsonPath("$.alreadyAddedCount").value(0));
        add(DATE.plusMonths(1), false, row(member, 1500)).andExpect(status().isCreated());
    }

    @Test
    void feeOfTheOldJob_countsAsAdded() throws Exception {
        Member member = member("Aare", any -> {
        });
        TestData.oldFee(entityManager, accountService, member.getId(), YearMonth.from(DATE), 500);
        LocalDate chargedOn = entityManager.createQuery("select c.claimDate from Claim c where c.member.id = :id", LocalDate.class)
                .setParameter("id", member.getId()).getSingleResult();

        list(chargedOn).andExpect(jsonPath("$.alreadyAddedCount").value(1));
        assertError(add(chargedOn, false, row(member, 1500)), 409, 174);
    }

    @Test
    void feeEnteredByHand_countsAsAdded_butADeletedOneOrAnotherClaimDoesNot() throws Exception {
        Member member = member("Aare", any -> {
        });
        claim(member, "Seltskondlik õhtu");
        list(DATE).andExpect(jsonPath("$.alreadyAddedCount").value(0));

        Claim entered = claim(member, "liikmemaks");
        list(DATE).andExpect(jsonPath("$.alreadyAddedCount").value(1));

        claimService.deleteClaim(entered.getId(), entered.getVersion(), admin.getId());
        list(DATE).andExpect(jsonPath("$.alreadyAddedCount").value(0));
    }

    // ---- the amounts ----

    @Test
    void settings_changeTheListAndAreLogged() throws Exception {
        member("Aare", any -> {
        });
        member("Bert", member -> member.setFlatFeeClub(true));

        saveSettings("{\"duesCents\":1700,\"clubDuesCents\":3300,\"version\":" + settingsVersion() + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duesCents").value(1700))
                .andExpect(jsonPath("$.version").value(settingsVersion()));

        AuditLog entry = entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class).setMaxResults(1).getSingleResult();
        assertThat(entry.getAction()).isEqualTo(AuditActionEnum.DUES_SETTINGS_SAVED);
        assertThat(entry.getCity().getId()).isEqualTo(city.getId());
        assertThat(entry.getDetails()).contains("15,00", "17,00", "30,00", "33,00");
        list(DATE).andExpect(jsonPath("$.rows[*].amountCents", contains(1700, 3300)));
        assertThat((Integer) JsonPath.read(bodyOf(send(get(DUES + "/settings").param("cityId", admin.getHomeCity().getId().toString()))),
                "$.duesCents")).isNotEqualTo(1700);
    }

    @Test
    void settings_oldVersion_returns409() throws Exception {
        long version = settingsVersion();
        saveSettings("{\"duesCents\":1700,\"clubDuesCents\":3300,\"version\":" + version + "}").andExpect(status().isOk());

        assertError(saveSettings("{\"duesCents\":1800,\"clubDuesCents\":3300,\"version\":" + version + "}"), 409, 105);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"duesCents\":0,\"clubDuesCents\":3000,\"version\":0}", "{\"duesCents\":1500,\"clubDuesCents\":-1,\"version\":0}",
            "{\"duesCents\":1500,\"version\":0}", "{\"duesCents\":1500,\"clubDuesCents\":1000001,\"version\":0}", "{\"duesCents\":1500,\"clubDuesCents\":3000}"})
    void settings_wrongInput_returns400(String body) throws Exception {
        assertError(saveSettings(body), 400, 103);
    }

    // ---- rights ----

    @Test
    void viewRight_showsButDoesNotAdd() throws Exception {
        Member member = member("Aare", any -> {
        });
        MockHttpSession viewer = treasurerSession(PermissionLevelEnum.VIEW);

        send(in(get(DUES)), viewer).andExpect(status().isOk());
        assertError(send(in(post(DUES)).contentType(MediaType.APPLICATION_JSON).content(body(DATE, false, row(member, 1500))), viewer), 403, 167);
        assertError(send(get(DUES).param("cityId", admin.getHomeCity().getId().toString()), viewer), 403, 167);

        send(in(post(DUES)).contentType(MediaType.APPLICATION_JSON).content(body(DATE, false, row(member, 1500))),
                treasurerSession(PermissionLevelEnum.EDIT)).andExpect(status().isCreated());
    }

    // ---- nothing is charged by itself ----

    @Test
    void startingTheApp_chargesNobody() {
        Member member = member("Aare", any -> {
        });

        applicationContext.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], applicationContext, Duration.ZERO));
        forget();

        assertThat(claims()).isEmpty();
        assertThat(balanceOf(member)).isZero();
        assertThat(entityManager.createQuery("select count(c) from MembershipCharge c where c.member.id = :id", Long.class)
                .setParameter("id", member.getId()).getSingleResult()).isZero();
    }

    // ---- helpers ----

    private ResultActions list(LocalDate date) throws Exception {
        return send(in(get(DUES)).param("date", date.toString()));
    }

    private ResultActions add(LocalDate date, boolean repeatConfirmed, String... rows) throws Exception {
        return sendJson(in(post(DUES)), body(date, repeatConfirmed, rows));
    }

    private static String body(LocalDate date, boolean repeatConfirmed, String... rows) {
        return "{\"date\":\"" + date + "\",\"repeatConfirmed\":" + repeatConfirmed + ",\"rows\":["
                + String.join(",", rows) + "]}";
    }

    private static String row(Member member, long amountCents) {
        return "{\"memberId\":" + member.getId() + ",\"amountCents\":" + amountCents + "}";
    }

    private ResultActions saveSettings(String body) throws Exception {
        return sendJson(in(put(DUES + "/settings")), body);
    }

    private long settingsVersion() throws Exception {
        return ((Number) JsonPath.read(bodyOf(send(in(get(DUES + "/settings")))), "$.version")).longValue();
    }

    private String todaysSource() {
        return "Lisatud " + LocalDate.now(clock).format(DateTimeFormatter.ofPattern("dd.MM"));
    }

    private List<Claim> claims() {
        return entityManager.createQuery("select c from Claim c join fetch c.member where c.city.id = :id and c.deletedAt is null order by c.position",
                Claim.class).setParameter("id", city.getId()).getResultList();
    }

    private Claim claim(Member member, String description) {
        claimService.addClaim(new ClaimData(member.getId(), city.getId(), 1500, description, DATE.plusDays(3), null, null, null, null),
                ClaimTypeEnum.MANUAL, null, admin.getId());
        forget();
        return claims().getLast();
    }

    private long balanceOf(Member member) {
        return TestData.balanceOf(entityManager, member);
    }

    // In the new city, on the level that pays
    private Member member(String name, Consumer<Member> change) {
        Member created = testSessions.createMember(MemberRoleEnum.MEMBER);
        change(created, member -> {
            member.setDisplayName(name);
            member.setHomeCity(entityManager.find(City.class, city.getId()));
            member.setLevel(entityManager.find(MembershipLevel.class, paying.getId()));
            change.accept(member);
        });
        return created;
    }

    private void change(Member of, Consumer<Member> change) {
        entityManager.flush();
        change.accept(entityManager.find(Member.class, of.getId()));
        forget();
    }

    private MembershipLevel level(boolean paysDues) {
        MembershipLevel level = new MembershipLevel();
        level.setName("Maksutase " + UUID.randomUUID());
        level.setSortOrder(100);
        level.setActive(true);
        level.setPaysDues(paysDues);
        level.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(level);
        return level;
    }

    private MockHttpSession treasurerSession(PermissionLevelEnum permissionLevel) throws Exception {
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        MockHttpSession session = testSessions.passwordSession(treasurer);
        Role role = new Role();
        role.setName("Laekur " + UUID.randomUUID());
        role.setCity(entityManager.find(City.class, city.getId()));
        role.getPermissions().put(AdminPageEnum.FEES, permissionLevel);
        role.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(role);
        entityManager.persist(new MemberRole(treasurer.getId(), role.getId()));
        forget();
        return session;
    }

    private MockHttpServletRequestBuilder in(MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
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
