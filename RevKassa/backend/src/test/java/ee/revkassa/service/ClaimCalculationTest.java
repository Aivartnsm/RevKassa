package ee.revkassa.service;

import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimState;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import ee.revkassa.persistence.purchase.PaymentMethodEnum;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.purchase.PurchaseStatusEnum;
import ee.revkassa.persistence.receipt.Receipt;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.receipt.ReceiptState;
import ee.revkassa.testdata.TestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The rules of docs/LAEKURI-TABEL.md 1, 2, 4 and 11. A state is written "remaining STATUS settledOn" for a claim or
 * purchase and "unused STATUS" for a receipt.
 */
@SpringBootTest
@Transactional
@Import(TestData.class)
class ClaimCalculationTest {

    private static final LocalDate DAY_1 = LocalDate.of(2026, 3, 1);
    private static final LocalDate DAY_5 = LocalDate.of(2026, 3, 5);
    private static final LocalDate DAY_9 = LocalDate.of(2026, 3, 9);

    @Autowired
    private ClaimService claimService;
    @Autowired
    private ReceiptService receiptService;
    @Autowired
    private AccountService accountService;
    @Autowired
    private ClaimRepository claimRepository;
    @Autowired
    private ReceiptRepository receiptRepository;
    @Autowired
    private MemberBalanceRepository memberBalanceRepository;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;

    private Member member;
    private Member admin;
    private City city;

    @BeforeEach
    void createMembers() {
        member = testData.member("claims@example.org", "claims-pin-hmac");
        admin = testData.member("claims-admin@example.org", "claims-admin-pin-hmac");
        city = member.getHomeCity();
    }

    @AfterEach
    void everyBalanceIsReceiptsMinusClaimsMinusPurchases() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    @Test
    void receiptCoversTheOldestClaimFirst_theNextPartly() {
        claim(1000, DAY_1);
        claim(1000, DAY_1);
        claim(1000, DAY_1);
        receipt(1500, DAY_5);

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05", "500 PARTLY_SETTLED null", "1000 OPEN null");
        assertThat(receipts()).containsExactly("0 USED");
        assertThat(balance()).isEqualTo(-1500);
    }

    @Test
    void oneReceiptCoversManyClaims_andOneClaimManyReceipts() {
        claim(300, DAY_1);
        claim(700, DAY_1);
        claim(2000, DAY_1);
        receipt(1000, DAY_5);
        receipt(1500, DAY_9);
        receipt(500, DAY_9.plusDays(1));

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05", "0 SETTLED 2026-03-05", "0 SETTLED 2026-03-10");
        assertThat(receipts()).containsOnly("0 USED");
    }

    @Test
    void prepayment_isUsedByALaterClaim_settledOnTheClaimsOwnDay() {
        receipt(1000, DAY_1);
        receipt(1000, DAY_1);
        assertThat(receipts()).containsExactly("1000 PREPAYMENT", "1000 PREPAYMENT");

        claim(1300, DAY_9);

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-09");
        assertThat(receipts()).containsExactly("0 USED", "700 PARTLY_USED");
        assertThat(balance()).isEqualTo(700);
    }

    @Test
    void zeroAndNegativeClaims_areAlwaysSettled() {
        claim(0, DAY_1);
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-01");
        assertThat(entryCount()).isZero();

        claim(1000, DAY_1);
        claim(-400, DAY_1);

        // The sheet's rule: a later correction does not lower an earlier claim, but it is in the running total
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-01", "1000 OPEN null", "0 SETTLED 2026-03-01");
        assertThat(balance()).isEqualTo(-600);
        claim(500, DAY_1);
        assertThat(claims().getLast()).isEqualTo("500 OPEN null");
        receipt(1100, DAY_5);
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05", "0 SETTLED 2026-03-05", "0 SETTLED 2026-03-05", "0 SETTLED 2026-03-05");
    }

    @Test
    void negativeReceipt_opensAClaimAgain() {
        claim(1000, DAY_1);
        receipt(1000, DAY_5);
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05");

        receipt(-300, DAY_9);

        assertThat(claims()).containsExactly("300 PARTLY_SETTLED null");
        assertThat(receipts()).containsExactly("0 USED", "0 USED");
        assertThat(balance()).isEqualTo(-300);
    }

    @Test
    void afterANegativeReceipt_theFirstReceiptThatReachedTheClaimCounts() {
        claim(1000, DAY_1);
        receipt(1000, DAY_5);
        receipt(-300, DAY_9);
        receipt(300, DAY_9.plusDays(3));

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05");
    }

    @Test
    void rowWithAnEarlierDate_goesLast() {
        claim(1000, DAY_9);
        claim(1000, DAY_1);
        receipt(1000, DAY_5);

        // The first one entered is covered, and not before its own date
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-09", "1000 OPEN null");
    }

    @Test
    void citiesAndMembersDoNotMix() {
        City other = testData.city("Nõuete testlinn", true);
        claim(1000, DAY_1);
        receiptService.addReceipt(receiptData(member, other, 1000, DAY_5), admin.getId());
        receiptService.addReceipt(receiptData(admin, city, 1000, DAY_5), admin.getId());

        assertThat(claims()).containsExactly("1000 OPEN null");
        assertThat(claimRepository.findStates(member.getId(), other.getId(), true)).isEmpty();
        assertThat(balance()).isEqualTo(-1000);
        assertThat(memberBalanceRepository.findBalanceCents(member.getId(), other.getId())).isEqualTo(1000);
    }

    @Test
    void purchaseBetweenClaims_isCoveredInItsPlace_andLeftOutWithoutBar() {
        claim(1000, DAY_1);
        Purchase purchase = purchase(500, PaymentMethodEnum.BALANCE);
        claim(1000, DAY_1);
        receipt(2000, DAY_5);

        List<ClaimState> states = claimRepository.findStates(member.getId(), city.getId(), true);
        assertThat(states).extracting(ClaimState::getPurchaseId).containsExactly(null, purchase.getId(), null);
        assertThat(states.get(1).getClaimId()).isNull();
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05", "0 SETTLED 2026-03-10", "500 PARTLY_SETTLED null");
        assertThat(claims(false)).containsExactly("0 SETTLED 2026-03-05", "0 SETTLED 2026-03-05");
        assertThat(balance()).isEqualTo(-500);
    }

    @Test
    void undonePurchaseAndCashPurchase_doNotCount() {
        Purchase undone = purchase(500, PaymentMethodEnum.BALANCE);
        purchase(700, PaymentMethodEnum.CASH);
        claim(1000, DAY_1);
        receipt(1000, DAY_5);
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-10", "500 PARTLY_SETTLED null");

        undone.setStatus(PurchaseStatusEnum.REVERSED);
        accountService.post(AccountPosting.purchaseReversal(member, undone, admin));

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05");
        assertThat(balance()).isZero();
    }

    @Test
    void changingAClaim_postsTheDifference_andKeepsItsPlace() {
        Long first = claim(1000, DAY_1);
        claim(1000, DAY_1);
        receipt(1000, DAY_5);

        claimService.updateClaim(first, versionOfClaim(first), claimData(member, city, 400, DAY_1), admin.getId());

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05", "400 PARTLY_SETTLED null");
        assertThat(balance()).isEqualTo(-400);
        assertThat(lastEntryCents()).isEqualTo(600);

        long entries = entryCount();
        claimService.updateClaim(first, versionOfClaim(first), claimData(member, city, 400, DAY_9), admin.getId());
        assertThat(entryCount()).isEqualTo(entries);
        assertThat(entityManager.find(Claim.class, first).getDueDate()).isEqualTo(DAY_9.plusDays(21));
    }

    @Test
    void movingAClaimAndAReceiptToAnotherMemberAndCity_changesBothBalances() {
        City other = testData.city("Nõuete testlinn", true);
        Long claim = claim(1000, DAY_1);
        Long receipt = receipt(300, DAY_5);

        claimService.updateClaim(claim, versionOfClaim(claim), claimData(admin, other, 800, DAY_1), admin.getId());
        receiptService.updateReceipt(receipt, versionOfReceipt(receipt), receiptData(admin, other, 200, DAY_5), admin.getId());

        assertThat(balance()).isZero();
        assertThat(memberBalanceRepository.findBalanceCents(admin.getId(), other.getId())).isEqualTo(-600);
    }

    @Test
    void deletedClaimAndReceipt_giveTheMoneyBack_andStayAsRows() {
        Long claim = claim(1000, DAY_1);
        claim(500, DAY_1);
        Long receipt = receipt(1000, DAY_5);

        claimService.deleteClaim(claim, versionOfClaim(claim), admin.getId());
        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05");
        assertThat(receipts()).containsExactly("500 PARTLY_USED");

        receiptService.deleteReceipt(receipt, versionOfReceipt(receipt), admin.getId());
        assertThat(claims()).containsExactly("500 OPEN null");
        assertThat(receipts()).isEmpty();
        assertThat(balance()).isEqualTo(-500);
        assertThat(entityManager.find(Claim.class, claim).getDeletedBy()).isEqualTo(admin);
        assertThatThrownBy(() -> claimService.deleteClaim(claim, versionOfClaim(claim), admin.getId()))
                .isInstanceOf(PrimaryKeyNotFoundException.class);
    }

    @Test
    void outdatedVersion_isRefused() {
        Long claim = claim(1000, DAY_1);
        Long receipt = receipt(1000, DAY_1);

        assertThatThrownBy(() -> claimService.updateClaim(claim, 99L, claimData(member, city, 1, DAY_1), admin.getId()))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThatThrownBy(() -> receiptService.deleteReceipt(receipt, 99L, admin.getId()))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(balance()).isZero();
    }

    @Test
    void receiptOfAnUnknownPayer_changesNoBalance_untilThePayerIsSet() {
        claim(1000, DAY_1);
        Long receipt = receiptService.addReceipt(new ReceiptData(null, city.getId(), 1000, "selgitus", DAY_5, "Sularaha", null, null), admin.getId());

        assertThat(claims()).containsExactly("1000 OPEN null");
        assertThat(receiptRepository.findStates(null, city.getId(), true)).filteredOn(state -> state.getReceiptId().equals(receipt))
                .extracting(state -> state.getUnusedCents() + " " + state.getStatus()).containsExactly("1000 PREPAYMENT");
        assertThat(balance()).isEqualTo(-1000);

        receiptService.updateReceipt(receipt, versionOfReceipt(receipt), receiptData(member, city, 1000, DAY_5), admin.getId());

        assertThat(claims()).containsExactly("0 SETTLED 2026-03-05");
        assertThat(balance()).isZero();
    }

    @Test
    void correction_becomesAClaimOrAReceipt() {
        accountService.post(AccountPosting.adjustment(member, city, -700, "liiga palju makstud", admin));
        accountService.post(AccountPosting.adjustment(member, city, 200, "sularaha", admin));

        assertThat(claims()).containsExactly("500 PARTLY_SETTLED null");
        assertThat(receipts()).containsExactly("0 USED");
        assertThat(entityManager.createQuery("select c.type || ' ' || c.description || ' ' || c.source from Claim c where c.member = :member", String.class)
                .setParameter("member", member).getSingleResult()).isEqualTo("MANUAL liiga palju makstud Parandus");
    }

    // Many random rows for several members, compared with the sheet's formulas written out one row at a time
    @Test
    void randomRows_giveTheSameResultAsTheSheetsFormulas() {
        Random random = new Random(57);
        List<Member> members = List.of(member, admin, testData.member("claims-3@example.org", "claims-3-pin-hmac"));
        for (int i = 0; i < 240; i++) {
            Member who = members.get(random.nextInt(members.size()));
            LocalDate day = DAY_1.plusDays(random.nextInt(60));
            switch (random.nextInt(8)) {
                case 0, 1, 2 -> claimService.addClaim(claimData(who, city, random.nextInt(30) * 100L, day), ClaimTypeEnum.MANUAL, null, admin.getId());
                case 3 -> claimService.addClaim(claimData(who, city, -random.nextInt(10) * 100L, day), ClaimTypeEnum.MANUAL, null, admin.getId());
                case 4 -> purchase(who, 100L + random.nextInt(9) * 50, PaymentMethodEnum.BALANCE);
                case 5, 6 -> receiptService.addReceipt(receiptData(who, city, random.nextInt(50) * 100L, day), admin.getId());
                default -> receiptService.addReceipt(receiptData(who, city, -random.nextInt(12) * 100L, day), admin.getId());
            }
        }
        for (Member who : members) {
            for (boolean withBar : new boolean[]{true, false}) {
                assertThat(claims(who, withBar)).isEqualTo(claimsByTheSheet(who, withBar)).hasSizeGreaterThan(20);
                assertThat(receipts(who, withBar)).isEqualTo(receiptsByTheSheet(who, withBar)).hasSizeGreaterThan(15);
            }
        }
    }

    @Test
    void fifteenThousandClaimsAndSevenThousandReceipts_areCalculatedWithinASecond() {
        entityManager.createNativeQuery("""
                insert into member (display_name, role, active, fee_exempt, level_id, home_city_id)
                select 'Koormus ' || n, 'MEMBER', true, true, :levelId, :cityId from generate_series(1, 200) n""")
                .setParameter("levelId", member.getLevel().getId()).setParameter("cityId", city.getId()).executeUpdate();
        String ids = "(select array_agg(id) from member where display_name like 'Koormus %')";
        entityManager.createNativeQuery("insert into claim (member_id, city_id, amount_cents, description, claim_date, due_date, type) "
                + "select (" + ids + ")[1 + n % 200], :cityId, 1500, 'Liikmemaks', date '2020-01-01' + n / 10, date '2020-02-01', 'DUES' "
                + "from generate_series(1, 15000) n").setParameter("cityId", city.getId()).executeUpdate();
        entityManager.createNativeQuery("insert into receipt (member_id, city_id, amount_cents, receipt_date) "
                + "select (" + ids + ")[1 + n % 200], :cityId, 3000, date '2020-01-01' + n / 5 from generate_series(1, 7000) n")
                .setParameter("cityId", city.getId()).executeUpdate();
        try {
            long start = System.nanoTime();
            List<ClaimState> claims = claimRepository.findStates(null, null, true);
            Duration claimTime = Duration.ofNanos(System.nanoTime() - start);
            start = System.nanoTime();
            List<ReceiptState> receipts = receiptRepository.findStates(null, null, true);
            Duration receiptTime = Duration.ofNanos(System.nanoTime() - start);
            start = System.nanoTime();
            var claimPage = claimRepository.findRows(null, null, null, true, true, null, null, null, null, "%maks%", "MEMBER", true, 51, 0);
            Duration claimPageTime = Duration.ofNanos(System.nanoTime() - start);
            start = System.nanoTime();
            var receiptPage = receiptRepository.findRows(null, null, null, true, false, null, null, null, null, "%koormus%", "MEMBER", true, 51, 0);
            Duration receiptPageTime = Duration.ofNanos(System.nanoTime() - start);

            assertThat(claims).hasSizeGreaterThanOrEqualTo(15000);
            assertThat(receipts).hasSizeGreaterThanOrEqualTo(7000);
            assertThat(claimTime).isLessThan(Duration.ofSeconds(1));
            assertThat(receiptTime).isLessThan(Duration.ofSeconds(1));
            assertThat(claimPage).hasSize(51);
            assertThat(receiptPage).hasSize(51);
            assertThat(claimPageTime).isLessThan(Duration.ofSeconds(1));
            assertThat(receiptPageTime).isLessThan(Duration.ofSeconds(1));
        } finally {
            // Written past the ledger on purpose; the check after each test must not see them
            entityManager.createNativeQuery("delete from claim where member_id in (select id from member where display_name like 'Koormus %')").executeUpdate();
            entityManager.createNativeQuery("delete from receipt where member_id in (select id from member where display_name like 'Koormus %')").executeUpdate();
        }
    }

    // ---- the sheet's formulas ----

    private record Item(long amountCents, LocalDate date) {
    }

    private List<Item> itemsOf(Member who, boolean withBar) {
        List<Object[]> rows = new ArrayList<>(entityManager.createQuery(
                "select c.position, c.amountCents, c.claimDate from Claim c where c.member = :who", Object[].class).setParameter("who", who).getResultList());
        if (withBar) {
            rows.addAll(entityManager.createQuery("select p.position, p.totalCents, cast(:day as LocalDate) from Purchase p where p.member = :who", Object[].class)
                    .setParameter("who", who).setParameter("day", PURCHASE_DAY).getResultList());
        }
        return inOrder(rows);
    }

    private List<Item> receiptsOf(Member who) {
        return inOrder(new ArrayList<>(entityManager.createQuery(
                "select r.position, r.amountCents, r.receiptDate from Receipt r where r.member = :who", Object[].class).setParameter("who", who).getResultList()));
    }

    private static List<Item> inOrder(List<Object[]> rows) {
        rows.sort((a, b) -> Long.compare((Long) a[0], (Long) b[0]));
        return rows.stream().map(row -> new Item((Long) row[1], (LocalDate) row[2])).toList();
    }

    private List<String> claimsByTheSheet(Member who, boolean withBar) {
        List<Item> receipts = receiptsOf(who);
        long received = receipts.stream().mapToLong(Item::amountCents).sum();
        List<String> result = new ArrayList<>();
        long owed = 0;
        for (Item item : itemsOf(who, withBar)) {
            owed += item.amountCents();
            long remaining = Math.max(0, Math.min(item.amountCents(), owed - received));
            if (remaining > 0) {
                result.add(remaining + (remaining == item.amountCents() ? " OPEN null" : " PARTLY_SETTLED null"));
                continue;
            }
            LocalDate settledOn = item.date();
            long running = 0;
            for (Item receipt : receipts) {
                running += receipt.amountCents();
                if (running >= owed) {
                    settledOn = receipt.date().isAfter(settledOn) ? receipt.date() : settledOn;
                    break;
                }
            }
            result.add("0 SETTLED " + settledOn);
        }
        return result;
    }

    private List<String> receiptsByTheSheet(Member who, boolean withBar) {
        long owed = itemsOf(who, withBar).stream().mapToLong(Item::amountCents).sum();
        List<String> result = new ArrayList<>();
        long running = 0;
        for (Item receipt : receiptsOf(who)) {
            running += receipt.amountCents();
            long unused = Math.max(0, Math.min(receipt.amountCents(), running - owed));
            result.add(unused + (unused == 0 ? " USED" : unused == receipt.amountCents() ? " PREPAYMENT" : " PARTLY_USED"));
        }
        return result;
    }

    // ---- helpers ----

    private static final LocalDate PURCHASE_DAY = LocalDate.of(2026, 3, 10);

    private Long claim(long amountCents, LocalDate day) {
        return claimService.addClaim(claimData(member, city, amountCents, day), ClaimTypeEnum.MANUAL, null, admin.getId());
    }

    private Long receipt(long amountCents, LocalDate day) {
        return receiptService.addReceipt(receiptData(member, city, amountCents, day), admin.getId());
    }

    private static ClaimData claimData(Member member, City city, long amountCents, LocalDate day) {
        return new ClaimData(member.getId(), city.getId(), amountCents, "Testnõue", day, null, "Test", null, null);
    }

    private static ReceiptData receiptData(Member member, City city, long amountCents, LocalDate day) {
        return new ReceiptData(member.getId(), city.getId(), amountCents, "selgitus", day, "Sularaha", null, null);
    }

    private Purchase purchase(long totalCents, PaymentMethodEnum paymentMethod) {
        return purchase(member, totalCents, paymentMethod);
    }

    private Purchase purchase(Member buyer, long totalCents, PaymentMethodEnum paymentMethod) {
        Purchase purchase = new Purchase();
        purchase.setMember(buyer);
        purchase.setCity(city);
        purchase.setTotalCents(totalCents);
        purchase.setStatus(PurchaseStatusEnum.COMPLETED);
        purchase.setPaymentMethod(paymentMethod);
        // Still 9 March in UTC, already the 10th in Tallinn
        purchase.setCreatedAt(OffsetDateTime.parse("2026-03-09T22:30:00Z"));
        entityManager.persist(purchase);
        if (paymentMethod == PaymentMethodEnum.BALANCE) {
            accountService.post(AccountPosting.purchase(buyer, totalCents, purchase));
        }
        return purchase;
    }

    private List<String> claims() {
        return claims(true);
    }

    private List<String> claims(boolean withBar) {
        return claims(member, withBar);
    }

    private List<String> claims(Member who, boolean withBar) {
        return claimRepository.findStates(who.getId(), city.getId(), withBar).stream()
                .map(state -> state.getRemainingCents() + " " + state.getStatus() + " " + state.getSettledOn()).toList();
    }

    private List<String> receipts() {
        return receipts(member, true);
    }

    private List<String> receipts(Member who, boolean withBar) {
        return receiptRepository.findStates(who.getId(), city.getId(), withBar).stream()
                .map(state -> state.getUnusedCents() + " " + state.getStatus()).toList();
    }

    private long balance() {
        return TestData.balanceOf(entityManager, member);
    }

    private Long versionOfClaim(Long id) {
        entityManager.flush();
        return entityManager.find(Claim.class, id).getVersion();
    }

    private Long versionOfReceipt(Long id) {
        entityManager.flush();
        return entityManager.find(Receipt.class, id).getVersion();
    }

    private long entryCount() {
        return entityManager.createQuery("select count(e) from AccountEntry e where e.member = :member", Long.class)
                .setParameter("member", member).getSingleResult();
    }

    private long lastEntryCents() {
        return entityManager.createQuery("select e.amountCents from AccountEntry e where e.member = :member order by e.id desc", Long.class)
                .setParameter("member", member).setMaxResults(1).getSingleResult();
    }
}
