package ee.revkassa.service;

import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.persistence.accountentry.AccountEntry;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.receipt.Receipt;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Keeps the claims and receipts in step with the ledger rows other parts of the app post, so that a member's balance is
 * always receipts - claims - bar purchases: a payment or a positive correction becomes a receipt; a fee or a negative
 * correction a claim. Monthly and event fees are claims of their own since B61 and B63; their ledger types are only in
 * older rows. A waiver or a refund lowers the claim of the same fee, and a claim given back whole is deleted.
 * Only AccountService.post makes and changes them. The conversion script of B57 follows the same rules.
 */
@Component
@RequiredArgsConstructor
class ClaimRecorder {

    private static final String BANK_SOURCE_PREFIX = "Swed ";
    private static final String CORRECTION_SOURCE = "Parandus";
    private static final String MEMBERSHIP_FEE = "Liikmemaks";
    private static final String CLUB_FEE = "Klubitasu";
    // "Lisatud 01.12", as the treasurer's sheet marks added fees
    private static final DateTimeFormatter ADDED_SOURCE = DateTimeFormatter.ofPattern("'Lisatud' dd.MM");

    private final ClaimRepository claimRepository;
    private final ReceiptRepository receiptRepository;
    private final RevkassaProperties properties;

    /**
     * Links the new row to its claim or receipt, making or changing that first. Purchases have none, and CLAIM and
     * RECEIPT rows already carry theirs.
     *
     * @param receiptDate the day a payment arrived; null = the row's own day
     */
    void linkTo(AccountEntry entry, LocalDate receiptDate) {
        switch (entry.getType()) {
            case PURCHASE, PURCHASE_REVERSAL, CLAIM, RECEIPT -> {
            }
            case PAYMENT -> entry.setReceipt(addReceipt(entry, BANK_SOURCE_PREFIX + entry.getCity().getName(), entry.getPayment().getReference(),
                    receiptDate != null ? receiptDate : dayOf(entry)));
            case ADJUSTMENT -> {
                if (entry.getAmountCents() > 0) {
                    entry.setReceipt(addReceipt(entry, CORRECTION_SOURCE, entry.getNote(), dayOf(entry)));
                } else {
                    entry.setClaim(addClaim(entry, ClaimTypeEnum.MANUAL, CORRECTION_SOURCE, entry.getNote()));
                }
            }
            case MEMBERSHIP_FEE, MEMBERSHIP_FEE_WAIVER -> entry.setClaim(addOrChangeClaim(entry,
                    claimRepository.findByMembershipCharge(entry.getMembershipCharge().getId()), ClaimTypeEnum.DUES,
                    entry.getMembershipCharge().getClubFee() ? CLUB_FEE : MEMBERSHIP_FEE));
            case EVENT_FEE, EVENT_FEE_REVERSAL -> entry.setClaim(addOrChangeClaim(entry,
                    claimRepository.findByEventParticipant(entry.getEventParticipant().getId()), ClaimTypeEnum.EVENT,
                    entry.getEventParticipant().getEvent().getName()));
        }
    }

    /**
     * What a waiver or a refund may still give back of the fee's claim: the treasurer may have changed it, deleted it or
     * moved it to another member or city since. Never negative; 0 = nothing to post.
     */
    long leftOf(MembershipCharge charge) {
        return leftOf(claimRepository.findByMembershipCharge(charge.getId()));
    }

    private static long leftOf(Optional<Claim> claim) {
        return claim.map(Claim::getAmountCents).filter(amountCents -> amountCents > 0).orElse(0L);
    }

    private Receipt addReceipt(AccountEntry entry, String source, String description, LocalDate receiptDate) {
        Receipt receipt = new Receipt();
        receipt.setMember(entry.getMember());
        receipt.setCity(entry.getCity());
        receipt.setAmountCents(entry.getAmountCents());
        receipt.setDescription(description);
        receipt.setReceiptDate(receiptDate);
        receipt.setSource(source);
        receipt.setCreatedBy(entry.getCreatedBy());
        receipt.setCreatedAt(entry.getCreatedAt());
        return receiptRepository.save(receipt);
    }

    // The ledger's sign is the member's: a fee of -500 is a claim of 500
    private Claim addOrChangeClaim(AccountEntry entry, Optional<Claim> existing, ClaimTypeEnum type, String description) {
        if (existing.isEmpty()) {
            return addClaim(entry, type, ADDED_SOURCE.format(dayOf(entry)), description);
        }
        Claim claim = existing.get();
        long amountCents = claim.getAmountCents() - entry.getAmountCents();
        if (amountCents == 0) {
            claim.setDeletedAt(entry.getCreatedAt());
            claim.setDeletedBy(entry.getCreatedBy());
        } else {
            claim.setAmountCents(amountCents);
        }
        return claim;
    }

    private Claim addClaim(AccountEntry entry, ClaimTypeEnum type, String source, String description) {
        Claim claim = new Claim();
        claim.setMember(entry.getMember());
        claim.setCity(entry.getCity());
        claim.setAmountCents(-entry.getAmountCents());
        claim.setDescription(description);
        claim.setClaimDate(dayOf(entry));
        claim.setDueDate(dayOf(entry).plusDays(properties.claim().dueDays()));
        claim.setSource(source);
        claim.setType(type);
        claim.setCreatedBy(entry.getCreatedBy());
        claim.setCreatedAt(entry.getCreatedAt());
        return claimRepository.save(claim);
    }

    private static LocalDate dayOf(AccountEntry entry) {
        return entry.getCreatedAt().atZoneSameInstant(ClockConfig.APP_ZONE).toLocalDate();
    }
}
