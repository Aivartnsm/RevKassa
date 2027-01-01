package ee.revkassa.persistence.claim;

import java.time.LocalDate;

/**
 * One claim as the treasurer sees it in the list.
 */
public interface ClaimRow {

    Long getClaimId();

    Long getPosition();

    Long getMemberId();

    String getMemberName();

    String getRegisterName();

    Long getCityId();

    String getCityName();

    Long getAmountCents();

    String getDescription();

    LocalDate getClaimDate();

    LocalDate getDueDate();

    // The member's claims and bar purchases in the city up to this row
    Long getRunningCents();

    Long getRemainingCents();

    ClaimStatusEnum getStatus();

    LocalDate getSettledOn();

    String getSource();

    String getTransactionType();

    String getNote();

    ClaimTypeEnum getType();

    Long getVersion();
}
