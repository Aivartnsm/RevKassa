package ee.revkassa.persistence.receipt;

import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;

/**
 * What was received in one month from one group of sources.
 */
public interface ReceiptMonthRow {

    // "2026-12"
    String getMonth();

    ReceiptGroupEnum getSourceGroup();

    Long getReceivedCents();
}
