package ee.revkassa.controller.admin.income.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClaimNameIncomeDto implements Serializable {
    private String description;
    private long settledCount;
    private long settledCents;
    // Of everything settled from the chosen source, 0.25 = 25%; 0 when that is 0 €
    private double share;
}
