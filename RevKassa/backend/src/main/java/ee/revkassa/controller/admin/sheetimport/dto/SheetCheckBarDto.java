package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// The sheet's claim "Baar 12-2026", which is the app's bar purchases of that month added up
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SheetCheckBarDto implements Serializable {
    private Long memberId;
    private String name;
    // "2026-12"
    private String month;
    private Long sheetCents;
    private Long appCents;
}
