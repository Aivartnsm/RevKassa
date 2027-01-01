package ee.revkassa.controller.admin.sheetimport.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class SheetImportRequestDto implements Serializable {

    // From the preview: only the file that was checked is imported
    @NotBlank
    @Size(max = 64)
    private String fileHash;

    // Only the people whose city or account the admin changed; the others get what the preview showed
    @NotNull
    @Size(max = 2000)
    private List<@NotNull @Valid SheetMemberChoiceDto> members;
}
