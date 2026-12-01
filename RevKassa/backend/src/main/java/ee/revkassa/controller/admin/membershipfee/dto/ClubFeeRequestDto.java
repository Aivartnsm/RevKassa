package ee.revkassa.controller.admin.membershipfee.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.io.Serializable;
import java.time.YearMonth;

@Data
public class ClubFeeRequestDto implements Serializable {

    // This month or later
    @NotNull
    private YearMonth validFrom;

    @NotNull
    @PositiveOrZero
    @Max(1_000_000)
    private Long amountCents;
}
