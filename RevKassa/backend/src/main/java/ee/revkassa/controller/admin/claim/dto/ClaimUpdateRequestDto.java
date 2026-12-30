package ee.revkassa.controller.admin.claim.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

// The whole claim: a field left out is emptied. Another city needs the right to edit there too
@Data
@EqualsAndHashCode(callSuper = true)
public class ClaimUpdateRequestDto extends ClaimRequestDto {

    @NotNull
    @Positive
    private Long cityId;

    @NotNull
    private Long version;
}
