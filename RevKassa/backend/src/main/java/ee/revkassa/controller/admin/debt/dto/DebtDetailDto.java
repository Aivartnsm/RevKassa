package ee.revkassa.controller.admin.debt.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DebtDetailDto implements Serializable {
    private DebtDto member;
    // In the order receipts cover them
    private List<OpenClaimDto> claims;
    // The oldest month first
    private List<OpenBarMonthDto> barMonths;
}
