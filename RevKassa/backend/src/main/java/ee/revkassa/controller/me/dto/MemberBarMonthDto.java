package ee.revkassa.controller.me.dto;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import lombok.Data;

import java.io.Serializable;

@Data
public class MemberBarMonthDto implements Serializable {
    // "2026-12"
    private String month;
    // Everything bought in the month, also what is already covered
    private Long amountCents;
    private Long remainingCents;
    private ClaimStatusEnum status;
}
