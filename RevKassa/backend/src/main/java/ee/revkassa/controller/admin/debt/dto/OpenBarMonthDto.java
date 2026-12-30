package ee.revkassa.controller.admin.debt.dto;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import lombok.Data;

import java.io.Serializable;

@Data
public class OpenBarMonthDto implements Serializable {
    private Long cityId;
    private String cityName;
    // "2026-12"
    private String month;
    // Everything bought in the month, also what is already covered
    private Long amountCents;
    private Long remainingCents;
    private ClaimStatusEnum status;
}
