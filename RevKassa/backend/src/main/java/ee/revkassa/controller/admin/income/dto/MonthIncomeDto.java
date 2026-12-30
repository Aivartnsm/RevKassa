package ee.revkassa.controller.admin.income.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MonthIncomeDto implements Serializable {
    // "2026-12"
    private String month;
    private IncomeTotalsDto totals;
}
