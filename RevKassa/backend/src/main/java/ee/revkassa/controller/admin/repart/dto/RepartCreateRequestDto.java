package ee.revkassa.controller.admin.repart.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// The list as the treasurer left it: rows may be removed, changed and added
@Data
public class RepartCreateRequestDto implements Serializable {

    private static final int MAX_ROWS = 1000;

    // From the preview
    @NotNull
    private UUID batchId;

    @NotNull
    private LocalDate date;

    // A member may be there more than once, e.g. for a companion
    @NotEmpty
    @Size(max = MAX_ROWS)
    private List<@NotNull @Valid RepartRowRequestDto> rows;

    // Reported as field "dateInRange" in ApiError.fieldErrors; catches a mistyped year
    @AssertTrue(message = "must be between 1990 and 2100")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isDateInRange() {
        return ClaimRequestDto.isInRange(date);
    }
}
