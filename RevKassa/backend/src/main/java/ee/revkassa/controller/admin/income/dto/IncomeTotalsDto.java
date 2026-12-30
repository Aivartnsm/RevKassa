package ee.revkassa.controller.admin.income.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class IncomeTotalsDto implements Serializable {
    // Whole amounts of the claims that were fully settled in the month
    private long settledCents;
    // By the receipt's own date
    private long receivedCents;
    // Received minus settled
    private long differenceCents;
    // Claims of 0 € count too
    private long settledCount;
}
