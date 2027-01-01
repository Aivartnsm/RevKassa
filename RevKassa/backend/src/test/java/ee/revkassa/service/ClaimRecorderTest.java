package ee.revkassa.service;

import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.event.Event;
import ee.revkassa.persistence.event.EventStatusEnum;
import ee.revkassa.persistence.eventparticipant.EventParticipant;
import ee.revkassa.persistence.eventparticipant.EventParticipantStatusEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.membershipcharge.MembershipChargeStatusEnum;
import ee.revkassa.persistence.payment.Payment;
import ee.revkassa.persistence.payment.PaymentMethodEnum;
import ee.revkassa.persistence.payment.PaymentStatusEnum;
import ee.revkassa.testdata.TestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the app posts itself also makes claims and receipts (B57).
 */
@SpringBootTest
@Transactional
@Import(TestData.class)
class ClaimRecorderTest {

    @Autowired
    private AccountService accountService;
    @Autowired
    private AccountEntryService accountEntryService;
    @Autowired
    private ClaimService claimService;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;

    private Member member;
    private Member admin;

    @BeforeEach
    void createMembers() {
        member = testData.member("recorder@example.org", "recorder-pin-hmac");
        admin = testData.member("recorder-admin@example.org", "recorder-admin-pin-hmac");
    }

    @AfterEach
    void balancesMatchClaimsAndReceipts() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    @Test
    void payment_becomesAReceiptFromTheCitysBank() {
        Payment payment = new Payment();
        payment.setMember(member);
        payment.setCity(member.getHomeCity());
        payment.setAmountCents(2000L);
        payment.setMethod(PaymentMethodEnum.BANK_TRANSFER);
        payment.setReference("detsember");
        payment.setStatus(PaymentStatusEnum.CONFIRMED);
        payment.setReportedAt(OffsetDateTime.now());
        entityManager.persist(payment);

        accountService.post(AccountPosting.payment(payment, null, admin));

        assertThat(query("select r.amountCents || ' ' || r.source || ' ' || r.description from Receipt r where r.member.id = :id"))
                .containsExactly("2000 Swed " + member.getHomeCity().getName() + " detsember");
    }

    @Test
    void membershipFee_becomesAClaim_andAWaiverDeletesIt() {
        MembershipCharge charge = new MembershipCharge();
        charge.setMember(member);
        charge.setCity(member.getHomeCity());
        charge.setLevel(member.getLevel());
        charge.setMonth(LocalDate.of(2026, 3, 1));
        charge.setAmountCents(1500L);
        charge.setClubFee(false);
        charge.setStatus(MembershipChargeStatusEnum.CHARGED);
        charge.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(charge);

        accountService.post(AccountPosting.membershipFee(charge));
        assertThat(claims()).containsExactly("1500 DUES Liikmemaks open");
        Claim claim = entityManager.createQuery("select c from Claim c where c.member.id = :id", Claim.class)
                .setParameter("id", member.getId()).getSingleResult();
        assertThat(claim.getDueDate()).isEqualTo(claim.getClaimDate().plusDays(21));

        accountService.post(AccountPosting.membershipFeeWaiver(charge, 1500, "Juhatuse otsus", admin));
        assertThat(claims()).containsExactly("1500 DUES Liikmemaks deleted");
    }

    @Test
    void eventFee_changesOneClaim_andANewOneIsMadeAfterRemoval() {
        EventParticipant participant = participant();

        accountService.post(AccountPosting.eventFee(participant, 1500, null, admin));
        accountService.post(AccountPosting.eventFee(participant, 500, "õhtusöök", admin));
        accountService.post(AccountPosting.eventFeeReversal(participant, 800, "lahkus varem", admin));
        assertThat(claims()).containsExactly("1200 EVENT Jõulupidu open");

        accountService.post(AccountPosting.eventFeeReversal(participant, 1200, null, admin));
        accountService.post(AccountPosting.eventFee(participant, 1000, null, admin));
        assertThat(claims()).containsExactly("1200 EVENT Jõulupidu deleted", "1000 EVENT Jõulupidu open");
    }

    @Test
    void treasurersClaim_isDescribedInTheMembersHistory() {
        ClaimData data = new ClaimData(member.getId(), member.getHomeCity().getId(), 900, "Ruumi rent", LocalDate.of(2026, 3, 1), null, null, null, null);
        Long claimId = claimService.addClaim(data, ClaimTypeEnum.MANUAL, null, admin.getId());
        claimService.deleteClaim(claimId, 0L, admin.getId());

        assertThat(accountEntryService.getMemberEntries(member.getId(), null, 0).getEntries())
                .extracting(entry -> entry.getAmountCents() + " " + entry.getDescription())
                .containsExactly("900 Nõue · Ruumi rent · kustutatud", "-900 Nõue · Ruumi rent");
    }

    private EventParticipant participant() {
        Event event = new Event();
        event.setCity(member.getHomeCity());
        event.setName("Jõulupidu");
        event.setStartsAt(OffsetDateTime.now());
        event.setStatus(EventStatusEnum.PUBLISHED);
        event.setSignupOpen(false);
        event.setCreatedBy(admin);
        event.setCreatedAt(OffsetDateTime.now());
        event.setUpdatedAt(OffsetDateTime.now());
        entityManager.persist(event);
        EventParticipant participant = new EventParticipant();
        participant.setEvent(event);
        participant.setMember(member);
        participant.setLevel(member.getLevel());
        participant.setFeeCents(1500L);
        participant.setStatus(EventParticipantStatusEnum.ACTIVE);
        participant.setAddedBy(admin);
        participant.setAddedAt(OffsetDateTime.now());
        entityManager.persist(participant);
        return participant;
    }

    private List<String> claims() {
        return query("select c.amountCents || ' ' || cast(c.type as string) || ' ' || c.description "
                + "|| case when c.deletedAt is null then ' open' else ' deleted' end from Claim c where c.member.id = :id order by c.position");
    }

    private List<String> query(String jpql) {
        return entityManager.createQuery(jpql, String.class).setParameter("id", member.getId()).getResultList();
    }
}
