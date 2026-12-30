package ee.revkassa.persistence.claim;

/**
 * One month of a member's bar purchases in one city that receipts have not fully covered.
 */
public interface OpenBarMonthRow {

    Long getCityId();

    String getCityName();

    // "2026-12", in Tallinn time
    String getMonth();

    // Everything bought in the month
    Long getAmountCents();

    Long getRemainingCents();

    ClaimStatusEnum getStatus();
}
