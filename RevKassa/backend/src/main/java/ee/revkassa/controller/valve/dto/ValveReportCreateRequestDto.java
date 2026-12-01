package ee.revkassa.controller.valve.dto;

import ee.revkassa.controller.common.dto.StocktakeLineDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * What a member on watch saves: notes, and optionally the counted beer (applied like a stocktake) and the counted
 * cash box (applied like an admin's count). At least one of the three.
 */
@Data
public class ValveReportCreateRequestDto implements Serializable {

    @Size(max = 1000)
    private String note;

    // Only the products counted; empty or missing = the beer was not counted
    @Size(max = 200)
    private List<@Valid @NotNull StocktakeLineDto> stockLines;

    // Missing = the cash box was not counted
    @PositiveOrZero
    @Max(100_000_000)
    private Long cashCountedCents;

    @AssertTrue
    private boolean isNotEmpty() {
        return (note != null && !note.isBlank()) || (stockLines != null && !stockLines.isEmpty()) || cashCountedCents != null;
    }
}
