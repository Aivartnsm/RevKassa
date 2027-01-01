package ee.revkassa.controller.admin.sheetimport.dto;

import ee.revkassa.service.SheetRowKindEnum;
import lombok.Data;

import java.io.Serializable;

// A claim or receipt that is not the same in both
@Data
public class SheetCheckRowDto implements Serializable {
    private SheetRowKindEnum kind;
    // The row on "Nõuded" or "Laekumised"; null = only in the app
    private Integer row;
    // The claim's or receipt's id and version; null = only in the sheet
    private Long id;
    private Long version;
    // false = the app has no member with this register name: it has to be added or corrected in the app first
    private Boolean memberKnown;
    // Where the row is, or would go; the admin may choose another one for a row that is only in the sheet
    private Long cityId;
    private String cityName;
    private SheetCheckRowValuesDto sheet;
    private SheetCheckRowValuesDto app;
}
