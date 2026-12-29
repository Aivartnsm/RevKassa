package ee.revkassa.persistence.claim;

import java.time.LocalDate;

/**
 * One claim or bar purchase with what receipts have covered of it. Exactly one of claimId and purchaseId is set.
 */
public interface ClaimState {

    Long getClaimId();

    Long getPurchaseId();

    Long getMemberId();

    Long getCityId();

    Long getPosition();

    Long getAmountCents();

    // 0 when settled, otherwise between 1 and the amount
    Long getRemainingCents();

    ClaimStatusEnum getStatus();

    // The day it was fully covered, never before the claim's own date; null while something remains
    LocalDate getSettledOn();
}
