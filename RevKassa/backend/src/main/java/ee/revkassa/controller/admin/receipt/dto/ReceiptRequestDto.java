package ee.revkassa.controller.admin.receipt.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import ee.revkassa.controller.admin.member.dto.AdjustmentCreateRequestDto;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// What the treasurer enters for one receipt
@Data
public class ReceiptRequestDto implements Serializable {

    // null = the payer is not known: nobody's balance changes until it is set
    @Positive
    private Long memberId;

    // Negative = paid back to the member
    @NotNull
    @Min(-AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS)
    @Max(AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS)
    private Long amountCents;

    @Size(max = ClaimRequestDto.MAX_TEXT_LENGTH)
    private String description;

    @NotNull
    private LocalDate receiptDate;

    // The name of an active receipt source; when editing, also the one the receipt already has
    @Size(max = ClaimRequestDto.MAX_SOURCE_LENGTH)
    private String source;

    @Size(max = ClaimRequestDto.MAX_SOURCE_LENGTH)
    private String transactionType;

    @Size(max = ClaimRequestDto.MAX_TEXT_LENGTH)
    private String note;

    // Reported as field "dateInRange" in ApiError.fieldErrors; catches a mistyped year
    @AssertTrue(message = "must be between 1990 and 2100")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isDateInRange() {
        return ClaimRequestDto.isInRange(receiptDate);
    }
}
