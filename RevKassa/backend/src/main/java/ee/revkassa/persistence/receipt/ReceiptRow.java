package ee.revkassa.persistence.receipt;

import java.time.LocalDate;

/**
 * One receipt as the treasurer sees it in the list; the member is null when the payer is not known.
 */
public interface ReceiptRow {

    Long getReceiptId();

    Long getPosition();

    Long getMemberId();

    String getMemberName();

    String getRegisterName();

    Long getCityId();

    String getCityName();

    Long getAmountCents();

    String getDescription();

    LocalDate getReceiptDate();

    // The member's receipts in the city up to this row; null when the payer is not known
    Long getRunningCents();

    Long getUnusedCents();

    ReceiptStatusEnum getStatus();

    String getSource();

    String getTransactionType();

    String getNote();

    Long getVersion();
}
