package ee.revkassa.controller.admin.income.dto;

import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * totals, claimNames and claims are of the chosen month and source; sources of the chosen month; recentMonths of neither.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyIncomeDto implements Serializable {
    // The chosen month, "2026-12"
    private String month;
    // null = all
    private ReceiptGroupEnum source;
    // Months when something was fully settled, the newest first
    private List<String> months;
    private IncomeTotalsDto totals;
    // Bar purchases of the month paid in cash on the spot; not in any other number and not of any source
    private long barCashCents;
    // The largest sum first
    private List<ClaimNameIncomeDto> claimNames;
    private List<MonthIncomeDto> recentMonths;
    private List<SourceIncomeDto> sources;
    private List<SettledClaimDto> claims;
}
