package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;

// The one import; only "imported" is filled while it is not done yet
@Data
public class SheetImportDto implements Serializable {
    private Boolean imported;
    private OffsetDateTime importedAt;
    private String importedBy;
    private Integer memberCount;
    private Integer claimCount;
    private Integer receiptCount;
    // How many results of the sheet differed from the app's calculation
    private Integer differenceCount;
    // When the sheet stopped being used beside the app; null = still in use
    private OffsetDateTime parallelEndedAt;
    private String parallelEndedBy;
}
