package ee.revkassa.controller.admin.dues.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.io.Serializable;

@Data
public class DuesSettingsUpdateRequestDto implements Serializable {
    private static final long MAX_AMOUNT_CENTS = 1_000_000;

    @NotNull
    @Positive
    @Max(MAX_AMOUNT_CENTS)
    private Long duesCents;

    // For the 30-klubi
    @NotNull
    @Positive
    @Max(MAX_AMOUNT_CENTS)
    private Long clubDuesCents;

    @NotNull
    private Long version;
}
