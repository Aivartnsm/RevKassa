package ee.revkassa.controller.admin.sheetimport.dto;

import ee.revkassa.service.SheetProblemEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetProblemDto implements Serializable {
    private SheetProblemEnum kind;
    private Boolean blocking;
    // The sheet's page and row; null when it is not about one row
    private String page;
    private Integer row;
    private String registerName;
}
