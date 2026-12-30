package ee.revkassa.controller.admin.claim.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

// One or more claims in one city; all of them are added or none
@Data
public class ClaimsCreateRequestDto implements Serializable {

    public static final int MAX_CLAIMS = 200;

    @NotNull
    @Size(min = 1, max = MAX_CLAIMS)
    private List<@NotNull @Valid ClaimRequestDto> claims;
}
