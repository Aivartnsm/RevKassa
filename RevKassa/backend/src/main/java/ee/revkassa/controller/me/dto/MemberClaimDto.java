package ee.revkassa.controller.me.dto;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// Without the treasurer's comment, source and transaction type
@Data
public class MemberClaimDto implements Serializable {
    private Long claimId;
    private String description;
    private LocalDate claimDate;
    private LocalDate dueDate;
    private Long amountCents;
    // What receipts have not covered yet
    private Long remainingCents;
    private ClaimStatusEnum status;
}
