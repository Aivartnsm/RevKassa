package ee.revkassa.service;

import ee.revkassa.persistence.accountentry.AccountEntryTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.event.Event;
import ee.revkassa.persistence.eventparticipant.EventParticipant;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.payment.Payment;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.receipt.Receipt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountPostingTest {

    private final City city = new City();
    private final Member member = new Member();
    private final Member admin = new Member();

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "PURCHASE, -250", "PURCHASE_REVERSAL, 250", "PAYMENT, 5000", "ADJUSTMENT, -100", "ADJUSTMENT, 100",
            "MEMBERSHIP_FEE, -500", "MEMBERSHIP_FEE_WAIVER, 500", "EVENT_FEE, -1500", "EVENT_FEE_REVERSAL, 1500",
            "CLAIM, -1500", "CLAIM, 1500", "RECEIPT, 1500", "RECEIPT, -1500"})
    void rightSign_withItsLinkAndNote_isAccepted(AccountEntryTypeEnum type, long amountCents) {
        assertThatNoException().isThrownBy(() -> valid(type, amountCents));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "PURCHASE, 250", "PURCHASE_REVERSAL, -250", "PAYMENT, -5000", "MEMBERSHIP_FEE, 500",
            "MEMBERSHIP_FEE_WAIVER, -500", "EVENT_FEE, 1500", "EVENT_FEE_REVERSAL, -1500"})
    void wrongSign_isRefused(AccountEntryTypeEnum type, long amountCents) {
        assertThatThrownBy(() -> valid(type, amountCents))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("amount");
    }

    @ParameterizedTest
    @EnumSource(AccountEntryTypeEnum.class)
    void zeroAmount_isRefusedForEveryType(AccountEntryTypeEnum type) {
        assertThatThrownBy(() -> valid(type, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void purchaseReversal_givesTheWholeTotalBackAndRecordsWhoUndid() {
        Purchase purchase = new Purchase();
        purchase.setTotalCents(900L);
        purchase.setCity(city);

        AccountPosting posting = AccountPosting.purchaseReversal(member, purchase, admin);

        assertThat(posting.type()).isEqualTo(AccountEntryTypeEnum.PURCHASE_REVERSAL);
        assertThat(posting.city()).isSameAs(city);
        assertThat(posting.amountCents()).isEqualTo(900);
        assertThat(posting.purchase()).isSameAs(purchase);
        assertThat(posting.createdBy()).isSameAs(admin);
    }

    @Test
    void payment_creditsThePayerTheWholeAmountAndRecordsTheAdmin() {
        Payment payment = new Payment();
        payment.setMember(member);
        payment.setCity(city);
        payment.setAmountCents(2500L);

        AccountPosting posting = AccountPosting.payment(payment, null, admin);

        assertThat(posting.type()).isEqualTo(AccountEntryTypeEnum.PAYMENT);
        assertThat(posting.city()).isSameAs(city);
        assertThat(posting.member()).isSameAs(member);
        assertThat(posting.amountCents()).isEqualTo(2500);
        assertThat(posting.payment()).isSameAs(payment);
        assertThat(posting.createdBy()).isSameAs(admin);
    }

    @Test
    void purchaseWithoutPurchaseLink_isRefused() {
        assertThatThrownBy(() -> new AccountPosting(member, city, AccountEntryTypeEnum.PURCHASE, -250,
                null, null, null, null, null, member))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("needs a PURCHASE link");
    }

    @Test
    void paymentWithAnExtraPurchaseLink_isRefused() {
        assertThatThrownBy(() -> new AccountPosting(member, city, AccountEntryTypeEnum.PAYMENT, 5000,
                new Purchase(), new Payment(), null, null, null, admin))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not have a PURCHASE link");
    }

    @Test
    void adjustmentWithBlankNote_isRefused() {
        assertThatThrownBy(() -> AccountPosting.adjustment(member, city, 100, "  ", admin))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("needs a note");
    }

    @Test
    void membershipFee_lowersTheBalanceByTheChargedAmountWithoutCreatedBy() {
        MembershipCharge charge = new MembershipCharge();
        charge.setMember(member);
        charge.setCity(city);
        charge.setAmountCents(3540L);

        AccountPosting posting = AccountPosting.membershipFee(charge);

        assertThat(posting.member()).isSameAs(member);
        assertThat(posting.type()).isEqualTo(AccountEntryTypeEnum.MEMBERSHIP_FEE);
        assertThat(posting.city()).isSameAs(city);
        assertThat(posting.amountCents()).isEqualTo(-3540);
        assertThat(posting.membershipCharge()).isSameAs(charge);
        assertThat(posting.createdBy()).isNull();
    }

    @Test
    void membershipFeeWaiver_givesTheWholeChargedAmountBackWithNoteAndAdmin() {
        MembershipCharge charge = new MembershipCharge();
        charge.setMember(member);
        charge.setCity(city);
        charge.setAmountCents(3540L);

        AccountPosting posting = AccountPosting.membershipFeeWaiver(charge, charge.getAmountCents(), "Juhatuse otsus", admin);

        assertThat(posting.type()).isEqualTo(AccountEntryTypeEnum.MEMBERSHIP_FEE_WAIVER);
        assertThat(posting.city()).isSameAs(city);
        assertThat(posting.amountCents()).isEqualTo(3540);
        assertThat(posting.membershipCharge()).isSameAs(charge);
        assertThat(posting.note()).isEqualTo("Juhatuse otsus");
        assertThat(posting.createdBy()).isSameAs(admin);
    }

    @Test
    void waiverWithoutNote_isRefused() {
        assertThatThrownBy(() -> new AccountPosting(member, city, AccountEntryTypeEnum.MEMBERSHIP_FEE_WAIVER, 500,
                null, null, new MembershipCharge(), null, null, admin))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void adjustment_stripsNote() {
        assertThat(AccountPosting.adjustment(member, city, -100, "  sularaha vahe  ", admin).note()).isEqualTo("sularaha vahe");
    }

    @Test
    void missingMember_isRefused() {
        assertThatThrownBy(() -> AccountPosting.adjustment(null, city, 100, "x", admin)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void missingCity_isRefused() {
        assertThatThrownBy(() -> AccountPosting.adjustment(member, null, 100, "x", admin)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void eventFee_goesToTheEventsCity_notTheMembersHomeCity() {
        Event event = new Event();
        event.setCity(city);
        EventParticipant participant = new EventParticipant();
        participant.setEvent(event);
        participant.setMember(member);

        assertThat(AccountPosting.eventFee(participant, 1500, null, admin).city()).isSameAs(city);
        assertThat(AccountPosting.eventFeeReversal(participant, 1500, null, admin).city()).isSameAs(city);
    }

    // A posting with the link the type needs and a note
    private AccountPosting valid(AccountEntryTypeEnum type, long amountCents) {
        return switch (type.getLink()) {
            case NONE -> new AccountPosting(member, city, type, amountCents, null, null, null, null, "märkus", admin);
            case PURCHASE -> new AccountPosting(member, city, type, amountCents, new Purchase(), null, null, null, "märkus", member);
            case PAYMENT -> new AccountPosting(member, city, type, amountCents, null, new Payment(), null, null, "märkus", admin);
            case MEMBERSHIP_CHARGE -> new AccountPosting(member, city, type, amountCents, null, null, new MembershipCharge(), null, "märkus", null);
            case CLAIM -> new AccountPosting(member, city, type, amountCents, null, null, null, null, new Claim(), null, null, null, admin);
            case RECEIPT -> new AccountPosting(member, city, type, amountCents, null, null, null, null, null, new Receipt(), null, null, admin);
            case EVENT_PARTICIPANT -> new AccountPosting(member, city, type, amountCents, null, null, null, new EventParticipant(), "märkus", admin);
        };
    }
}
