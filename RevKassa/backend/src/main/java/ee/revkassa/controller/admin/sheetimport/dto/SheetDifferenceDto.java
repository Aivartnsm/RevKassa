package ee.revkassa.controller.admin.sheetimport.dto;

import ee.revkassa.service.SheetDifferenceEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetDifferenceDto implements Serializable {
    private SheetDifferenceEnum kind;
    // The row on "Nõuded" or "Laekumised"; null when it is not about one row
    private Integer row;
    private String registerName;
    // The claim, month or source it is about
    private String label;
    // Ready to show, in Estonian; null = only the other one has it
    private String sheetValue;
    private String appValue;
    // A known mistake of the sheet itself
    private Boolean expected;
}
