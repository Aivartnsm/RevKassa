package ee.revkassa.controller.admin.debt.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * The totals are over the members listed. Resigned and deceased members are only in the two former numbers.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DebtOverviewDto implements Serializable {
    private long memberCount;
    private long debtorCount;
    private long openClaimCount;
    // Debts only: somebody's prepaid money does not make it smaller
    private long debtCents;
    private long overdueCents;
    private long formerDebtorCount;
    private long formerDebtCents;
    private List<CityIbanDto> ibans;
    private List<DebtDto> members;
}
