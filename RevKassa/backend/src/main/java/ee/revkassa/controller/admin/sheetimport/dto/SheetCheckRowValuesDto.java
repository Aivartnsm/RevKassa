package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetCheckRowValuesDto implements Serializable {
    // The register name, or the app's name of a member without one; null = the payer is not known
    private String name;
    private Long amountCents;
    private String description;
    private LocalDate date;
    private String source;
    private String transactionType;
    private String note;
}
