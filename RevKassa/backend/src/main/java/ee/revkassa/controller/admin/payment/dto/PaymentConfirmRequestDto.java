package ee.revkassa.controller.admin.payment.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import jakarta.validation.constraints.AssertTrue;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class PaymentConfirmRequestDto implements Serializable {

    // The day the money reached the account; null = today
    private LocalDate receiptDate;

    // Reported as field "dateInRange" in ApiError.fieldErrors; catches a mistyped year
    @AssertTrue(message = "must be between 1990 and 2100")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isDateInRange() {
        return ClaimRequestDto.isInRange(receiptDate);
    }
}
