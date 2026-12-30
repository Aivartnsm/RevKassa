package ee.revkassa.controller.admin.receipt.dto;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
public class ReceiptSourceRequestDto implements Serializable {

    // Unique regardless of case
    @NotBlank
    @Size(max = ClaimRequestDto.MAX_SOURCE_LENGTH)
    private String name;

    @NotNull
    private ReceiptGroupEnum reportGroup;

    @NotNull
    private Boolean active;
}
