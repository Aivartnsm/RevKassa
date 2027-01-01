package ee.revkassa.controller.me.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// Without the treasurer's comment, source and transaction type
@Data
public class MemberReceiptDto implements Serializable {
    private Long receiptId;
    private LocalDate receiptDate;
    private String description;
    // Negative = paid back to the member
    private Long amountCents;
}
