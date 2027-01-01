package ee.revkassa.controller.admin.claim.dto;

import ee.revkassa.controller.admin.member.dto.AdjustmentCreateRequestDto;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// What the treasurer enters for one claim
@Data
public class ClaimRequestDto implements Serializable {

    public static final int MAX_TEXT_LENGTH = 500;
    public static final int MAX_SOURCE_LENGTH = 100;
    private static final int MIN_YEAR = 1990;
    private static final int MAX_YEAR = 2100;

    @NotNull
    @Positive
    private Long memberId;

    // 0 and negative (a correction) are allowed
    @NotNull
    @Min(-AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS)
    @Max(AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS)
    private Long amountCents;

    @NotBlank
    @Size(max = MAX_TEXT_LENGTH)
    private String description;

    @NotNull
    private LocalDate claimDate;

    // null = claimDate + 21 days (revkassa.claim.due-days)
    private LocalDate dueDate;

    @Size(max = MAX_SOURCE_LENGTH)
    private String source;

    @Size(max = MAX_SOURCE_LENGTH)
    private String transactionType;

    @Size(max = MAX_TEXT_LENGTH)
    private String note;

    // Reported as field "datesInRange" in ApiError.fieldErrors; catches a mistyped year
    @AssertTrue(message = "must be between 1990 and 2100")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isDatesInRange() {
        return isInRange(claimDate) && isInRange(dueDate);
    }

    // Also for a receipt's date; null is another rule's concern
    public static boolean isInRange(LocalDate date) {
        return date == null || (date.getYear() >= MIN_YEAR && date.getYear() <= MAX_YEAR);
    }
}
