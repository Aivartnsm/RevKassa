package ee.revkassa.controller.admin.cash;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.accountentry.AccountEntry;
import ee.revkassa.persistence.cashmovement.CashMovement;
import ee.revkassa.persistence.cashmovement.CashMovementTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.purchase.PaymentMethodEnum;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.service.StockMove;
import ee.revkassa.service.StockService;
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
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B43: cash purchases leave the member's balance alone and go into the cash box ledger; admins see the box and move
 * money in and out of it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class CashFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestData testData;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private StockService stockService;
    @Autowired
    private EntityManager entityManager;

    private Member member;
    private MockHttpSession memberSession;
    private MockHttpSession adminSession;
    private Product lager;

    @BeforeEach
    void setUp() throws Exception {
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        memberSession = testSessions.passwordSession(member);
        adminSession = testSessions.adminSession();
        Member stocker = testSessions.createMember(MemberRoleEnum.ADMIN);
        lager = testData.product("Kassa Test Lager", 250, 970, true);
        stockService.move(StockMove.delivery(lager, 10, null, null, stocker));
    }

    // ---- cash purchase ----

    @Test
    void cashPurchase_leavesBalanceAloneAndPutsMoneyInTheBox() throws Exception {
        long boxBefore = boxBalance();

        buy(UUID.randomUUID(), 500, "CASH")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMethod").value("CASH"))
                .andExpect(jsonPath("$.totalCents").value(500))
                .andExpect(jsonPath("$.balanceCents").value(0));

        Purchase purchase = onlyPurchase();
        assertThat(purchase.getPaymentMethod()).isEqualTo(PaymentMethodEnum.CASH);
        assertThat(entriesOf(member)).isEmpty();
        List<CashMovement> rows = cashRowsOf(purchase);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getType()).isEqualTo(CashMovementTypeEnum.SALE);
        assertThat(rows.getFirst().getAmountCents()).isEqualTo(500);
        assertThat(rows.getFirst().getCreatedBy().getId()).isEqualTo(member.getId());
        assertThat(boxBalance()).isEqualTo(boxBefore + 500);
        assertThat(entityManager.find(Product.class, lager.getId()).getStockQty()).isEqualTo(8);
    }

    @Test
    void balancePurchase_byDefault_writesNoCashRow() throws Exception {
        buy(UUID.randomUUID(), 500, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMethod").value("BALANCE"))
                .andExpect(jsonPath("$.balanceCents").value(-500));

        assertThat(cashRowsOf(onlyPurchase())).isEmpty();
    }

    @Test
    void cashPurchase_sentTwice_isInTheBoxOnce() throws Exception {
        UUID requestId = UUID.randomUUID();
        buy(requestId, 500, "CASH").andExpect(status().isCreated());
        buy(requestId, 500, "CASH").andExpect(status().isOk());

        assertThat(cashRowsOf(onlyPurchase())).hasSize(1);
    }

    @Test
    void cashPurchaseUndone_takesMoneyBackOutOfTheBox() throws Exception {
        long boxBefore = boxBalance();
        buy(UUID.randomUUID(), 500, "CASH").andExpect(status().isCreated());
        Purchase purchase = onlyPurchase();

        mockMvc.perform(post("/api/purchases/" + purchase.getId() + "/undo").with(csrf()).session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVERSED"))
                .andExpect(jsonPath("$.balanceCents").value(0));
        forget();

        assertThat(cashRowsOf(purchase)).extracting(CashMovement::getType, CashMovement::getAmountCents)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(CashMovementTypeEnum.SALE, 500L),
                        org.assertj.core.groups.Tuple.tuple(CashMovementTypeEnum.SALE_REVERSAL, -500L));
        assertThat(entriesOf(member)).isEmpty();
        assertThat(boxBalance()).isEqualTo(boxBefore);
        assertThat(entityManager.find(Product.class, lager.getId()).getStockQty()).isEqualTo(10);
    }

    @Test
    void cashPurchase_showsInAdminListsAsCash() throws Exception {
        buy(UUID.randomUUID(), 500, "CASH").andExpect(status().isCreated());

        mockMvc.perform(get("/api/admin/members/" + member.getId() + "/purchases").session(adminSession))
                .andExpect(jsonPath("$.purchases[0].paymentMethod").value("CASH"));
        mockMvc.perform(get("/api/admin/dashboard").session(adminSession))
                .andExpect(jsonPath("$.recentPurchases[0].paymentMethod").value("CASH"));
    }

    // ---- the box ----

    @Test
    void cash_listsSaleWithBuyerNewestFirst() throws Exception {
        buy(UUID.randomUUID(), 500, "CASH").andExpect(status().isCreated());

        mockMvc.perform(get("/api/admin/cash").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceCents").value(boxBalance()))
                .andExpect(jsonPath("$.movements[0].type").value("SALE"))
                .andExpect(jsonPath("$.movements[0].amountCents").value(500))
                .andExpect(jsonPath("$.movements[0].buyerId").value(member.getId()))
                .andExpect(jsonPath("$.movements[0].buyerName").value(member.getDisplayName()))
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    void withdrawalAndDeposit_moveTheBalance() throws Exception {
        buy(UUID.randomUUID(), 500, "CASH").andExpect(status().isCreated());
        long box = boxBalance();

        move("DEPOSIT", 2000, "Vahetusraha")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceCents").value(box + 2000))
                .andExpect(jsonPath("$.movements[0].type").value("DEPOSIT"))
                .andExpect(jsonPath("$.movements[0].note").value("Vahetusraha"));
        move("WITHDRAWAL", box + 2000, "  Viidud panka  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceCents").value(0))
                .andExpect(jsonPath("$.movements[0].amountCents").value(-(box + 2000)))
                .andExpect(jsonPath("$.movements[0].note").value("Viidud panka"));
    }

    @Test
    void withdrawal_moreThanInTheBox_returns400WithCode160AndWritesNothing() throws Exception {
        long box = boxBalance();

        move("WITHDRAWAL", box + 1, "Liiga palju")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(160));
        assertThat(boxBalance()).isEqualTo(box);
    }

    @Test
    void count_recordsTheDifferenceAsCorrection() throws Exception {
        buy(UUID.randomUUID(), 500, "CASH").andExpect(status().isCreated());
        long box = boxBalance();

        move("COUNT", box - 50, "Õhtune loendus")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceCents").value(box - 50))
                .andExpect(jsonPath("$.movements[0].type").value("CORRECTION"))
                .andExpect(jsonPath("$.movements[0].amountCents").value(-50));
        // A count that matches is recorded too, with 0
        move("COUNT", box - 50, "Kontroll")
                .andExpect(jsonPath("$.movements[0].amountCents").value(0));
    }

    @Test
    void move_invalidFields_returns400() throws Exception {
        move("DEPOSIT", 100, " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(103));
        move("DEPOSIT", 0, "Null").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(103));
        move("WITHDRAWAL", -5, "Miinus").andExpect(status().isBadRequest());
        move("STEAL", 5, "Ei").andExpect(status().isBadRequest());
    }

    @Test
    void cash_byMemberOrPinAdmin_returns403() throws Exception {
        for (MockHttpSession session : List.of(memberSession, testSessions.pinSession(MemberRoleEnum.ADMIN))) {
            mockMvc.perform(get("/api/admin/cash").session(session)).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/cash/movements").with(csrf()).session(session)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"DEPOSIT\",\"amountCents\":1,\"note\":\"x\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    // ---- helpers ----

    private ResultActions buy(UUID requestId, long expectedTotalCents, String paymentMethod) throws Exception {
        String method = paymentMethod == null ? "" : ",\"paymentMethod\":\"" + paymentMethod + "\"";
        ResultActions result = mockMvc.perform(post("/api/purchases").with(csrf()).session(memberSession)
                .contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"" + requestId + "\",\"expectedTotalCents\":"
                        + expectedTotalCents + method + ",\"lines\":[{\"productId\":" + lager.getId() + ",\"quantity\":2}]}"));
        forget();
        return result;
    }

    private ResultActions move(String action, long amountCents, String note) throws Exception {
        ResultActions result = mockMvc.perform(post("/api/admin/cash/movements").with(csrf()).session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"" + action + "\",\"amountCents\":" + amountCents + ",\"note\":\"" + note + "\"}"));
        forget();
        return result;
    }

    private long boxBalance() throws Exception {
        String body = mockMvc.perform(get("/api/admin/cash").session(adminSession)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.balanceCents")).longValue();
    }

    private Purchase onlyPurchase() {
        List<Purchase> purchases = entityManager.createQuery("select p from Purchase p where p.member.id = :id", Purchase.class)
                .setParameter("id", member.getId()).getResultList();
        assertThat(purchases).hasSize(1);
        return purchases.getFirst();
    }

    private List<CashMovement> cashRowsOf(Purchase purchase) {
        return entityManager.createQuery(
                        "select c from CashMovement c join fetch c.createdBy where c.purchase.id = :id order by c.id", CashMovement.class)
                .setParameter("id", purchase.getId()).getResultList();
    }

    private List<AccountEntry> entriesOf(Member someone) {
        return entityManager.createQuery("select e from AccountEntry e where e.member.id = :id", AccountEntry.class)
                .setParameter("id", someone.getId()).getResultList();
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
