package ee.revkassa.controller.admin.member;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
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

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B45: the 30-klubi is a flag on the member, and every event is free for them. Their membership fee is in AdminDuesFlowTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class FlatFeeClubFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private EntityManager entityManager;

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
        clubMember = memberOn(level, "Klubi Liige");
        clubMember.setFlatFeeClub(true);
        regular = memberOn(level, "Tavaline Liige");
        forget();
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

    private String updateBody(Member member, String flatFeeClub) {
        Member fresh = entityManager.find(Member.class, member.getId());
        String flag = flatFeeClub == null ? "" : ",\"flatFeeClub\":" + flatFeeClub;
        return "{\"displayName\":\"" + fresh.getDisplayName() + "\",\"email\":\"" + fresh.getEmail()
                + "\",\"role\":\"MEMBER\",\"active\":true,\"levelId\":" + level.getId()
                + ",\"version\":" + fresh.getVersion() + flag + "}";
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
