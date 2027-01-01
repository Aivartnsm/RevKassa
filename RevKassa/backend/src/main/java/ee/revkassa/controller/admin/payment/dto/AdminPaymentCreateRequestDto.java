package ee.revkassa.controller.admin.payment.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import ee.revkassa.controller.payment.dto.PaymentCreateRequestDto;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// A payment the admin saw on the bank statement (or got in cash) and enters as confirmed at once
@Data
public class AdminPaymentCreateRequestDto implements Serializable {

    @NotNull
    @Positive
    private Long memberId;

    @NotNull
    @Positive
    private Long amountCents;

    @Size(max = PaymentCreateRequestDto.MAX_REFERENCE_LENGTH)
    private String reference;

    // The day the money reached the account; null = today
    private LocalDate receiptDate;

    // Reported as field "dateInRange" in ApiError.fieldErrors; catches a mistyped year
    @AssertTrue(message = "must be between 1990 and 2100")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isDateInRange() {
        return ClaimRequestDto.isInRange(receiptDate);
    }
}
