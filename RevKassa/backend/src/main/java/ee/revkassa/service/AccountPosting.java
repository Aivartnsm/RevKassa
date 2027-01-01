package ee.revkassa.service;

import ee.revkassa.persistence.accountentry.AccountEntryTypeEnum;
import ee.revkassa.persistence.accountentry.AccountEntryTypeEnum.AccountEntryLinkEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.eventparticipant.EventParticipant;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.payment.Payment;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.receipt.Receipt;

import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

/**
 * One balance change to post with AccountService.post. Only valid combinations can be built: the type fixes the sign
 * of the amount, which link must be present (and that no other is) and whether a note is required. Breaking a rule is
 * a programming error (IllegalArgumentException), not a user error: callers validate user input first.
 * Create it with the method for the type; each task adds its own (fee waiver in B24, event fees in B29, ...).
 *
 * @param city      whose balance changes: the city of the purchase, payment, fee or event it comes from
 * @param receiptDate only for a payment: the day the money arrived, null = the day it is posted
 * @param createdBy the member or admin who caused it; null only when the app itself posts (monthly fee job)
 */
public record AccountPosting(Member member, City city, AccountEntryTypeEnum type, long amountCents, Purchase purchase,
                             Payment payment, MembershipCharge membershipCharge, EventParticipant eventParticipant, Claim claim,
                             Receipt receipt, LocalDate receiptDate, String note, Member createdBy) {

    public AccountPosting {
        Objects.requireNonNull(member, "member");
        Objects.requireNonNull(city, "city");
        Objects.requireNonNull(type, "type");
        if (!type.getSign().allows(amountCents)) {
            throw new IllegalArgumentException(type + " needs a " + type.getSign() + " amount, got " + amountCents);
        }
        validateLinks(type, Map.of(
                AccountEntryLinkEnum.PURCHASE, purchase != null,
                AccountEntryLinkEnum.PAYMENT, payment != null,
                AccountEntryLinkEnum.MEMBERSHIP_CHARGE, membershipCharge != null,
                AccountEntryLinkEnum.EVENT_PARTICIPANT, eventParticipant != null,
                AccountEntryLinkEnum.CLAIM, claim != null,
                AccountEntryLinkEnum.RECEIPT, receipt != null));
        note = note == null || note.isBlank() ? null : note.strip();
        if (type.isNoteRequired() && note == null) {
            throw new IllegalArgumentException(type + " needs a note");
        }
    }

    // Every type but CLAIM and RECEIPT
    public AccountPosting(Member member, City city, AccountEntryTypeEnum type, long amountCents, Purchase purchase, Payment payment,
                          MembershipCharge membershipCharge, EventParticipant eventParticipant, String note, Member createdBy) {
        this(member, city, type, amountCents, purchase, payment, membershipCharge, eventParticipant, null, null, null, note, createdBy);
    }

    /**
     * The member's own purchase: the balance goes down by the total.
     */
    public static AccountPosting purchase(Member member, long totalCents, Purchase purchase) {
        return new AccountPosting(member, purchase.getCity(), AccountEntryTypeEnum.PURCHASE, -totalCents, purchase, null, null, null, null, member);
    }

    /**
     * Undoing a purchase: the whole total back to the member who bought. createdBy is the member themselves or an admin.
     */
    public static AccountPosting purchaseReversal(Member member, Purchase purchase, Member reversedBy) {
        return new AccountPosting(member, purchase.getCity(), AccountEntryTypeEnum.PURCHASE_REVERSAL, purchase.getTotalCents(), purchase,
                null, null, null, null, reversedBy);
    }

    /**
     * A payment an admin confirmed (or entered as confirmed): its whole amount to the payer's balance.
     */
    public static AccountPosting payment(Payment payment, LocalDate receiptDate, Member admin) {
        return new AccountPosting(payment.getMember(), payment.getCity(), AccountEntryTypeEnum.PAYMENT, payment.getAmountCents(), null,
                payment, null, null, null, null, receiptDate, null, admin);
    }

    /**
     * An admin's manual correction of the balance in one city, either direction (B17). The note says why.
     */
    public static AccountPosting adjustment(Member member, City city, long amountCents, String note, Member admin) {
        return new AccountPosting(member, city, AccountEntryTypeEnum.ADJUSTMENT, amountCents, null, null, null, null, note, admin);
    }

    /**
     * A monthly fee as the app charged it by itself until B61 (no createdBy); nothing makes new ones.
     */
    public static AccountPosting membershipFee(MembershipCharge charge) {
        return new AccountPosting(charge.getMember(), charge.getCity(), AccountEntryTypeEnum.MEMBERSHIP_FEE, -charge.getAmountCents(),
                null, null, charge, null, null, null);
    }

    /**
     * An admin cancels a charged fee: what is left of its claim back, usually the whole charged amount. The note says why and is shown to the member.
     */
    public static AccountPosting membershipFeeWaiver(MembershipCharge charge, long amountCents, String note, Member admin) {
        return new AccountPosting(charge.getMember(), charge.getCity(), AccountEntryTypeEnum.MEMBERSHIP_FEE_WAIVER, amountCents,
                null, null, charge, null, note, admin);
    }

    /**
     * A participant's event fee, or its rise, as the app charged it until B63; nothing makes new ones.
     */
    public static AccountPosting eventFee(EventParticipant participant, long amountCents, String note, Member admin) {
        return new AccountPosting(participant.getMember(), participant.getEvent().getCity(), AccountEntryTypeEnum.EVENT_FEE, -amountCents, null, null,
                null, participant, note, admin);
    }

    /**
     * Such a fee back to the participant, wholly or in part, as it was until B63; nothing makes new ones.
     */
    public static AccountPosting eventFeeReversal(EventParticipant participant, long amountCents, String note, Member admin) {
        return new AccountPosting(participant.getMember(), participant.getEvent().getCity(), AccountEntryTypeEnum.EVENT_FEE_REVERSAL, amountCents, null,
                null, null, participant, note, admin);
    }

    /**
     * The treasurer added, changed or deleted a claim: the difference to the balance of the claim's member and city.
     */
    public static AccountPosting claim(Claim claim, long amountCents, String note, Member admin) {
        return new AccountPosting(claim.getMember(), claim.getCity(), AccountEntryTypeEnum.CLAIM, amountCents, null, null, null, null,
                claim, null, null, note, admin);
    }

    /**
     * The same for a receipt; its member must be known.
     */
    public static AccountPosting receipt(Receipt receipt, long amountCents, String note, Member admin) {
        return new AccountPosting(receipt.getMember(), receipt.getCity(), AccountEntryTypeEnum.RECEIPT, amountCents, null, null, null, null,
                null, receipt, null, note, admin);
    }

    // Exactly the link the type needs, no other
    private static void validateLinks(AccountEntryTypeEnum type, Map<AccountEntryLinkEnum, Boolean> present) {
        present.forEach((link, isPresent) -> {
            if (isPresent != (link == type.getLink())) {
                throw new IllegalArgumentException(type + (isPresent ? " must not have a " : " needs a ") + link + " link");
            }
        });
    }
}
