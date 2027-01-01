package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class SheetPreviewDto implements Serializable {
    // To send back with the import
    private String fileHash;
    // false = a problem marked as blocking must be corrected in the sheet first
    private Boolean importable;
    private Integer claimCount;
    private Integer receiptCount;
    // Everyone who would be imported, by register name
    private List<SheetPreviewMemberDto> members;
    private List<SheetProblemDto> problems;
    // Claims and receipts already in the app that look like one of the sheet: after the import they would be there twice
    private List<SheetDuplicateDto> duplicates;
    // All of them; the list has the first 500, the unexpected ones first
    private Integer differenceCount;
    private Integer unexpectedDifferenceCount;
    private List<SheetDifferenceDto> differences;
}
