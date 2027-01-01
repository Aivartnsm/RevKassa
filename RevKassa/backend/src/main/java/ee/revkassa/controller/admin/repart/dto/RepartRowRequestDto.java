package ee.revkassa.controller.admin.repart.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import ee.revkassa.controller.admin.member.dto.AdjustmentCreateRequestDto;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
public class RepartRowRequestDto implements Serializable {

    @NotNull
    @Positive
    private Long memberId;

    // 0 = the 30-klubi: also added, as in the sheet
    @NotNull
    @PositiveOrZero
    @Max(AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS)
    private Long amountCents;

    @NotBlank
    @Size(max = ClaimRequestDto.MAX_TEXT_LENGTH)
    private String description;
}
