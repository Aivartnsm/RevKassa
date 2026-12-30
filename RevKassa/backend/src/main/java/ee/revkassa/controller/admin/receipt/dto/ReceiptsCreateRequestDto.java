package ee.revkassa.controller.admin.receipt.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimsCreateRequestDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

// One or more receipts in one city; all of them are added or none
@Data
public class ReceiptsCreateRequestDto implements Serializable {

    @NotNull
    @Size(min = 1, max = ClaimsCreateRequestDto.MAX_CLAIMS)
    private List<@NotNull @Valid ReceiptRequestDto> receipts;
}
