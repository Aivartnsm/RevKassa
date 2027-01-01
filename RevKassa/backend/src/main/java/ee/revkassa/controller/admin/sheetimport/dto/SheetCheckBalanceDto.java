package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// Positive = a debt, as in the sheet. Without the bar, all cities added up
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetCheckBalanceDto implements Serializable {
    // null = the app has no such member
    private Long memberId;
    private String name;
    private Long sheetCents;
    private Long appCents;
}
