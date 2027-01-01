package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

// Each list has the first 500; summary has the real numbers
@Data
public class SheetCheckDto implements Serializable {
    // To send back when rows are taken over
    private String fileHash;
    private SheetCheckSummaryDto summary;
    // false = the sheet has rows that cannot be read (problems): nothing can be taken over until they are corrected
    private Boolean canTakeOver;
    private List<SheetProblemDto> problems;
    private List<SheetCheckRowDto> onlyInSheet;
    private List<SheetCheckRowDto> onlyInApp;
    private List<SheetCheckRowDto> changed;
    // Whose rows are in another order, so other claims of theirs are paid; any take-over puts them in the sheet's order
    private List<String> reorderedMembers;
    private List<SheetCheckBalanceDto> balances;
    private List<SheetCheckMonthDto> months;
    private List<SheetCheckBarDto> barMonths;
}
