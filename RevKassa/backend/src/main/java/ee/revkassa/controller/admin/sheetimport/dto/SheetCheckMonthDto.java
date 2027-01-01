package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// "Igakuised tulud" of one month, without the bar
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetCheckMonthDto implements Serializable {
    // "2026-12"
    private String month;
    private Long sheetSettledCents;
    private Long appSettledCents;
    private Long sheetReceivedCents;
    private Long appReceivedCents;
    private Long sheetSettledCount;
    private Long appSettledCount;
}
