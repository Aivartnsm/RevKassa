package ee.revkassa.controller.admin.claim.dto;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class ClaimDto implements Serializable {
    private Long claimId;
    // The place in the order receipts cover claims in; shared with bar purchases and receipts, so it has gaps
    private Long position;
    private Long memberId;
    private String memberName;
    // "Perenimi, Eesnimi"; null = not in the register
    private String registerName;
    private Long cityId;
    private String cityName;
    private Long amountCents;
    private String description;
    private LocalDate claimDate;
    private LocalDate dueDate;
    // The member's claims and bar purchases in the city up to this one
    private Long runningCents;
    // The bar counts: receipts cover purchases and claims in the same order
    private Long remainingCents;
    private ClaimStatusEnum status;
    // null while something remains
    private LocalDate settledOn;
    private String source;
    private String transactionType;
    private String note;
    private ClaimTypeEnum type;
    private Long version;
}
