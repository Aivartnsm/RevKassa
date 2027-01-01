package ee.revkassa.controller.admin.sheetimport.dto;

import ee.revkassa.service.SheetRowKindEnum;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.io.Serializable;

// One difference of the comparison to make as in the sheet: row alone = add it, id alone = delete it, both = change it
@Data
public class SheetTakeOverRowDto implements Serializable {
    @NotNull
    private SheetRowKindEnum kind;
    @Positive
    private Integer row;
    @Positive
    private Long id;
    // With id: as in the comparison
    private Long version;
    // Only for a new row: another city than the one offered
    @Positive
    private Long cityId;
}
