package ee.revkassa.controller.admin.sheetimport.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class SheetTakeOverRequestDto implements Serializable {
    // From the comparison: only the file that was compared is used
    @NotBlank
    @Size(max = 64)
    private String fileHash;
    // May be empty: then only the order is taken from the sheet
    @NotNull
    @Size(max = 1000)
    private List<@NotNull @Valid SheetTakeOverRowDto> rows;
}
