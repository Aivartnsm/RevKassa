package ee.revkassa.controller.me;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.purchase.PaymentMethodEnum;
import ee.revkassa.persistence.purchase.PurchaseStatusEnum;
import ee.revkassa.service.AccountPosting;
import ee.revkassa.service.AccountService;
import ee.revkassa.service.ClaimData;
import ee.revkassa.service.ClaimService;
import ee.revkassa.service.ReceiptData;
import ee.revkassa.service.ReceiptService;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B64: GET /api/me/claims through the real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class MemberClaimFlowTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 1);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private ClaimService claimService;
    @Autowired
    private ReceiptService receiptService;
    @Autowired
    private AccountService accountService;
    @Autowired
    private EntityManager entityManager;

    private Member member;
    private MockHttpSession session;
    private Member admin;
    private City home;

    @BeforeEach
    void createMember() throws Exception {
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        session = testSessions.passwordSession(member);
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        home = member.getHomeCity();
    }

    @AfterEach
    void balancesMatchClaimsAndReceipts() {
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    @Test
    void withoutRows_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/me/claims").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void showsOpenClaimsBarMonthsAndReceipts_whichAddUpToTheDebt() throws Exception {
        claim(member, home, 500, "Tasutud nõue");
        claim(member, home, 1500, "Jõulupidu");
        buy(250, "2026-11-30T21:59:00Z"); // 23:59 on 30 November in Tallinn
        buy(400, "2026-11-30T22:01:00Z"); // 1 December in Tallinn
        receipt(900, DAY);

        mockMvc.perform(get("/api/me/claims").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cityId").value(home.getId()))
                .andExpect(jsonPath("$[0].cityName").value(home.getName()))
                .andExpect(jsonPath("$[0].balanceCents").value(-1750))
                .andExpect(jsonPath("$[0].creditCents").value(0))
                .andExpect(jsonPath("$[0].claims.length()").value(1))
                .andExpect(jsonPath("$[0].claims[0].description").value("Jõulupidu"))
                .andExpect(jsonPath("$[0].claims[0].claimDate").value("2026-11-01"))
                .andExpect(jsonPath("$[0].claims[0].dueDate").value("2026-11-22"))
                .andExpect(jsonPath("$[0].claims[0].amountCents").value(1500))
                .andExpect(jsonPath("$[0].claims[0].remainingCents").value(1100))
                .andExpect(jsonPath("$[0].claims[0].status").value("PARTLY_SETTLED"))
                .andExpect(jsonPath("$[0].barMonths[0].month").value("2026-11"))
                .andExpect(jsonPath("$[0].barMonths[0].remainingCents").value(250))
                .andExpect(jsonPath("$[0].barMonths[1].month").value("2026-12"))
                .andExpect(jsonPath("$[0].barMonths[1].remainingCents").value(400))
                .andExpect(jsonPath("$[0].receipts[0].amountCents").value(900))
                .andExpect(jsonPath("$[0].receipts[0].receiptDate").value("2026-11-01"));
    }

    // The treasurer's own texts must never reach the member
    @Test
    void treasurersCommentSourceAndTransactionType_areNotShown() throws Exception {
        claimService.addClaim(new ClaimData(member.getId(), home.getId(), 500, "Nõue", DAY, null, "salaallikas", "salaliik", "salakommentaar"),
                ClaimTypeEnum.MANUAL, null, admin.getId());
        receiptService.addReceipt(new ReceiptData(member.getId(), home.getId(), 100, "Laekumine", DAY, null, "salaliik", "salakommentaar"), admin.getId());
        entityManager.find(Member.class, member.getId()).setTreasurerComment("salakommentaar");
        entityManager.flush();

        String json = mockMvc.perform(get("/api/me/claims").session(session)).andReturn().getResponse().getContentAsString();

        assertThat(json).contains("Nõue", "Laekumine").doesNotContain("sala");
        assertThat(JsonPath.<Map<String, Object>>read(json, "$[0].claims[0]")).doesNotContainKeys("note", "source", "transactionType");
    }

    @Test
    void negativeClaim_isShownAsCredit() throws Exception {
        claim(member, home, 1000, "Liikmemaks");
        claim(member, home, -300, "Soodustus");

        mockMvc.perform(get("/api/me/claims").session(session))
                .andExpect(jsonPath("$[0].balanceCents").value(-700))
                .andExpect(jsonPath("$[0].claims[0].remainingCents").value(1000))
                .andExpect(jsonPath("$[0].creditCents").value(300));
    }

    @Test
    void prepayment_leavesNothingOpen() throws Exception {
        claim(member, home, 1000, "Liikmemaks");
        receipt(1500, DAY);

        mockMvc.perform(get("/api/me/claims").session(session))
                .andExpect(jsonPath("$[0].balanceCents").value(500))
                .andExpect(jsonPath("$[0].creditCents").value(0))
                .andExpect(jsonPath("$[0].claims.length()").value(0));
    }

    @Test
    void eachCityIsApart_sortedByName() throws Exception {
        City other = new City();
        other.setName("Aaa linn");
        other.setActive(true);
        other.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(other);
        claim(member, home, 1000, "Kodus");
        claim(member, other, 700, "Mujal");
        receipt(1000, DAY);

        mockMvc.perform(get("/api/me/claims").session(session))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].cityName").value("Aaa linn"))
                .andExpect(jsonPath("$[0].balanceCents").value(-700))
                .andExpect(jsonPath("$[0].claims[0].description").value("Mujal"))
                .andExpect(jsonPath("$[0].receipts.length()").value(0))
                .andExpect(jsonPath("$[1].balanceCents").value(0))
                .andExpect(jsonPath("$[1].claims.length()").value(0));
    }

    @Test
    void receipts_areTheTwentyNewestByDate() throws Exception {
        for (int day = 1; day <= 22; day++) {
            receipt(100, LocalDate.of(2026, 11, day));
        }

        String json = mockMvc.perform(get("/api/me/claims").session(session)).andReturn().getResponse().getContentAsString();

        List<String> dates = JsonPath.read(json, "$[0].receipts[*].receiptDate");
        assertThat(dates).hasSize(20).startsWith("2026-11-22").endsWith("2026-11-03");
    }

    @Test
    void anotherMembersClaims_areNeverShown() throws Exception {
        claim(admin, home, 1000, "Võõras nõue");
        String adminId = admin.getId().toString();

        mockMvc.perform(get("/api/me/claims").param("memberId", adminId).session(session)).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/admin/claims").param("memberId", adminId).session(session)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/debts/" + adminId).session(session)).andExpect(status().isForbidden());
    }

    @Test
    void withoutSession_returns401() throws Exception {
        mockMvc.perform(get("/api/me/claims")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value(115));
    }

    private void claim(Member owner, City city, long cents, String description) {
        claimService.addClaim(new ClaimData(owner.getId(), city.getId(), cents, description, DAY, null, null, null, null),
                ClaimTypeEnum.MANUAL, null, admin.getId());
    }

    private void receipt(long cents, LocalDate day) {
        receiptService.addReceipt(new ReceiptData(member.getId(), home.getId(), cents, null, day, null, null, null), admin.getId());
    }

    private void buy(long cents, String instant) {
        Purchase purchase = new Purchase();
        purchase.setMember(member);
        purchase.setCity(home);
        purchase.setTotalCents(cents);
        purchase.setStatus(PurchaseStatusEnum.COMPLETED);
        purchase.setPaymentMethod(PaymentMethodEnum.BALANCE);
        purchase.setCreatedAt(OffsetDateTime.parse(instant));
        entityManager.persist(purchase);
        accountService.post(AccountPosting.purchase(member, cents, purchase));
    }
}
