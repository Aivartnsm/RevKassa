package ee.revkassa.persistence.claim;

import java.time.LocalDate;

/**
 * A claim that receipts have not fully covered.
 */
public interface OpenClaimRow {

    Long getClaimId();

    Long getCityId();

    String getCityName();

    String getDescription();

    LocalDate getClaimDate();

    LocalDate getDueDate();

    Long getAmountCents();

    Long getRemainingCents();

    ClaimStatusEnum getStatus();
}
