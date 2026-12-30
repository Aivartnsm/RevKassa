package ee.revkassa.controller.admin.income.dto;

import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SourceIncomeDto implements Serializable {
    private ReceiptGroupEnum source;
    private IncomeTotalsDto totals;
}
