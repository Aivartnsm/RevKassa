package ee.revkassa.controller.admin.membershipfee;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.membershipfee.MembershipFee;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.service.MembershipChargeService;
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
import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B45: "35€ klubi" members pay the club fee instead of their level's monthly fee, and every event is free for them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class ClubFeeFlowTest {

    private static final YearMonth MONTH = YearMonth.of(2099, 10);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private MembershipChargeService membershipChargeService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private Clock clock;

    private Member admin;
    private MockHttpSession adminSession;
    private MembershipLevel level;
    private Member clubMember;
    private Member regular;

    @BeforeEach
    void setUp() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        level = level();
        levelFee(MONTH, 3540);
        clubMember = memberOn(level, "Klubi Liige");
        clubMember.setFlatFeeClub(true);
        regular = memberOn(level, "Tavaline Liige");
        forget();
    }

    // ---- the monthly fee ----

    @Test
    void clubMember_paysTheClubFeeInsteadOfTheLevelFee() throws Exception {
        saveClubFee(MONTH, 4000).andExpect(status().isOk());

        membershipChargeService.chargeMember(clubMember.getId(), MONTH);
        membershipChargeService.chargeMember(regular.getId(), MONTH);
        forget();

        assertThat(chargeOf(clubMember).getAmountCents()).isEqualTo(4000);
        assertThat(chargeOf(clubMember).getClubFee()).isTrue();
        assertThat(chargeOf(regular).getAmountCents()).isEqualTo(3540);
        assertThat(chargeOf(regular).getClubFee()).isFalse();
        send(get("/api/admin/fees/charges").param("month", MONTH.toString()))
                .andExpect(jsonPath("$.charges[?(@.memberId == " + clubMember.getId() + ")].clubFee").value(true));
        mockMvc.perform(get("/api/me/entries").session(testSessions.passwordSession(clubMember)))
                .andExpect(jsonPath("$.entries[0].description").value(org.hamcrest.Matchers.startsWith("Klubitasu")));
    }

    @Test
    void feeExemptClubMember_isNotCharged() throws Exception {
        entityManager.find(Member.class, clubMember.getId()).setFeeExempt(true);
        forget();

        assertThat(membershipChargeService.chargeMember(clubMember.getId(), MONTH)).isFalse();
    }

    // ---- setting the club fee ----

    @Test
    void getClubFee_showsTheScheduledChangeAndMemberCount() throws Exception {
        saveClubFee(MONTH, 4000).andExpect(status().isOk());

        send(get("/api/admin/fees/club"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[0].validFrom").value(MONTH.toString()))
                .andExpect(jsonPath("$.history[0].amountCents").value(4000))
                .andExpect(jsonPath("$.memberCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void saveClubFee_pastMonth_returns403WithCode139() throws Exception {
        saveClubFee(YearMonth.now(clock).minusMonths(1), 4000)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(139));
    }

    @Test
    void saveClubFee_chargedMonth_returns403WithCode140() throws Exception {
        saveClubFee(MONTH, 4000).andExpect(status().isOk());
        membershipChargeService.chargeMember(clubMember.getId(), MONTH);
        forget();

        saveClubFee(MONTH, 5000)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(140));
    }

    @Test
    void saveClubFee_negative_returns400() throws Exception {
        saveClubFee(MONTH, -1).andExpect(status().isBadRequest());
    }

    // ---- the member's flag ----

    @Test
    void memberUpdate_setsTheFlag_andLeavingItOutKeepsIt() throws Exception {
        send(put("/api/admin/members/" + regular.getId()).contentType(MediaType.APPLICATION_JSON).content(updateBody(regular, "true")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flatFeeClub").value(true));
        send(put("/api/admin/members/" + regular.getId()).contentType(MediaType.APPLICATION_JSON).content(updateBody(regular, null)))
                .andExpect(jsonPath("$.flatFeeClub").value(true));
    }

    // ---- events ----

    @Test
    void events_areFreeForClubMembers() throws Exception {
        String created = send(post("/api/admin/events").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Klubi pidu " + UUID.randomUUID() + "\",\"startsAt\":\"2099-12-12T19:00:00+02:00\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long eventId = ((Number) JsonPath.read(created, "$.eventId")).longValue();
        send(put("/api/admin/events/" + eventId + "/fees").contentType(MediaType.APPLICATION_JSON).content(
                "{\"periods\":[{\"validFrom\":null,\"fees\":[{\"levelId\":" + level.getId() + ",\"amountCents\":1500}]}],\"version\":0}"))
                .andExpect(status().isOk());
        send(post("/api/admin/events/" + eventId + "/publish")).andExpect(status().isOk());

        mockMvc.perform(get("/api/events").session(testSessions.passwordSession(clubMember)))
                .andExpect(jsonPath("$[?(@.eventId == " + eventId + ")].feeCents").value(0));
        send(post("/api/admin/events/" + eventId + "/participants").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberIds\":[" + clubMember.getId() + "," + regular.getId() + "]}"))
                .andExpect(jsonPath("$.event.participants[?(@.memberId == " + clubMember.getId() + ")].feeCents").value(0))
                .andExpect(jsonPath("$.event.participants[?(@.memberId == " + regular.getId() + ")].feeCents").value(1500));
    }

    // ---- helpers ----

    private ResultActions saveClubFee(YearMonth validFrom, long amountCents) throws Exception {
        return send(post("/api/admin/fees/club").contentType(MediaType.APPLICATION_JSON)
                .content("{\"validFrom\":\"" + validFrom + "\",\"amountCents\":" + amountCents + "}"));
    }

    private String updateBody(Member member, String flatFeeClub) {
        Member fresh = entityManager.find(Member.class, member.getId());
        String flag = flatFeeClub == null ? "" : ",\"flatFeeClub\":" + flatFeeClub;
        return "{\"displayName\":\"" + fresh.getDisplayName() + "\",\"email\":\"" + fresh.getEmail()
                + "\",\"role\":\"MEMBER\",\"active\":true,\"feeExempt\":false,\"levelId\":" + level.getId()
                + ",\"version\":" + fresh.getVersion() + flag + "}";
    }

    private MembershipCharge chargeOf(Member member) {
        return entityManager.createQuery(
                        "select c from MembershipCharge c where c.member.id = :id and c.month = :month", MembershipCharge.class)
                .setParameter("id", member.getId())
                .setParameter("month", MONTH.atDay(1))
                .getSingleResult();
    }

    private Member memberOn(MembershipLevel memberLevel, String name) {
        Member member = testSessions.createMember(MemberRoleEnum.MEMBER);
        member.setDisplayName(name);
        member.setLevel(memberLevel);
        entityManager.flush();
        return member;
    }

    private MembershipLevel level() {
        MembershipLevel newLevel = new MembershipLevel();
        newLevel.setName("Klubitase " + UUID.randomUUID());
        newLevel.setSortOrder(100);
        newLevel.setActive(true);
        newLevel.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(newLevel);
        return newLevel;
    }

    private void levelFee(YearMonth validFrom, long amountCents) {
        MembershipFee fee = new MembershipFee();
        fee.setCity(admin.getHomeCity());
        fee.setLevel(level);
        fee.setValidFrom(validFrom.atDay(1));
        fee.setAmountCents(amountCents);
        fee.setCreatedBy(admin);
        fee.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(fee);
        entityManager.flush();
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(adminSession));
        forget();
        return result;
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
