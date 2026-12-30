package ee.revkassa.controller.admin.debt.dto;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class OpenClaimDto implements Serializable {
    private Long claimId;
    private Long cityId;
    private String cityName;
    private String description;
    private LocalDate claimDate;
    private LocalDate dueDate;
    private Long amountCents;
    private Long remainingCents;
    private ClaimStatusEnum status;
}
