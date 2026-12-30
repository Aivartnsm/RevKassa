package ee.revkassa.controller.admin.income.dto;

import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class SettledClaimDto implements Serializable {
    // null = the member's bar purchases of claimMonth that were settled on the same day
    private Long claimId;
    private String description;
    // "2026-12"
    private String claimMonth;
    // null for the bar
    private LocalDate claimDate;
    private Long memberId;
    private String memberName;
    // "Perenimi, Eesnimi"; null = not in the register
    private String registerName;
    private Long cityId;
    private String cityName;
    private LocalDate settledOn;
    private Long amountCents;
    // null = no receipt up to that day, or it has no source
    private String source;
    private ReceiptGroupEnum sourceGroup;
}
