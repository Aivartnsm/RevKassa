package ee.revkassa.persistence.claim;

/**
 * What was fully settled in one month.
 */
public interface SettledMonthRow {

    // "2026-12"
    String getMonth();

    Long getSettledCount();

    Long getSettledCents();
}
