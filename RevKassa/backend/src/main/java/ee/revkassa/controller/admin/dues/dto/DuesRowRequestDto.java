package ee.revkassa.controller.admin.dues.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.io.Serializable;

@Data
public class DuesRowRequestDto implements Serializable {
    @NotNull
    @Positive
    private Long memberId;

    // As the list showed it; the server compares it with its own
    @NotNull
    @Positive
    private Long amountCents;
}
