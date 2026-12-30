package ee.revkassa.persistence.claim;

import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;

import java.time.LocalDate;

/**
 * One settled claim, or a member's bar purchases of one month that were settled on the same day.
 */
public interface SettledClaimRow {

    // null = the bar
    Long getClaimId();

    String getDescription();

    // The month of the claim date or of the purchases, "2026-12"
    String getClaimMonth();

    // null for the bar
    LocalDate getClaimDate();

    Long getMemberId();

    String getMemberName();

    String getRegisterName();

    Long getCityId();

    String getCityName();

    LocalDate getSettledOn();

    Long getAmountCents();

    // Of the member's last receipt up to that day; null = no receipt or it has no source
    String getSource();

    ReceiptGroupEnum getSourceGroup();
}
