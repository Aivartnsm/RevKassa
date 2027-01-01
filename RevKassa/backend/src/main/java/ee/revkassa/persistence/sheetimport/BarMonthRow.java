package ee.revkassa.persistence.sheetimport;

/**
 * What one member bought at the bar on their balance in one month, all cities together.
 */
public interface BarMonthRow {

    Long getMemberId();

    String getMemberName();

    String getRegisterName();

    // "2026-12"
    String getMonth();

    Long getAmountCents();
}
