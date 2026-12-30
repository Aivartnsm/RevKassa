package ee.revkassa.controller.admin.dues.dto;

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

@Data
public class DuesCreateRequestDto implements Serializable {
    private static final int MAX_ROWS = 1000;

    @NotNull
    private LocalDate date;

    @NotEmpty
    @Size(max = MAX_ROWS)
    private List<@NotNull @Valid DuesRowRequestDto> rows;

    // true = add although the city already has membership fees in the month
    private boolean repeatConfirmed;

    // Reported as field "dateInRange" in ApiError.fieldErrors; catches a mistyped year
    @AssertTrue(message = "must be between 1990 and 2100")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isDateInRange() {
        return ClaimRequestDto.isInRange(date);
    }

    // Reported as field "membersUnique" in ApiError.fieldErrors
    @AssertTrue(message = "a member is listed more than once")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isMembersUnique() {
        return rows == null || rows.stream().filter(row -> row != null).map(DuesRowRequestDto::getMemberId).distinct().count() == rows.size();
    }
}
