package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;

// One comparison with the sheet: how many differences of each kind there were
@Data
public class SheetCheckSummaryDto implements Serializable {
    private OffsetDateTime checkedAt;
    private String checkedBy;
    // All the others added up; 0 = everything matched
    private Integer differenceCount;
    private Integer onlyInSheetCount;
    private Integer onlyInAppCount;
    private Integer changedCount;
    private Integer orderCount;
    private Integer balanceCount;
    private Integer monthCount;
    private Integer barCount;
}
