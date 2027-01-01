package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;

// Same member, amount and date. Exactly one of claimId and receiptId is set
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetDuplicateDto implements Serializable {
    private Long claimId;
    private Long receiptId;
    // The row on "Nõuded" or "Laekumised"
    private Integer row;
    private String registerName;
    private Long amountCents;
    private LocalDate date;
    // The app's
    private String description;
}
