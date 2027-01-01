package ee.revkassa.controller.admin.receipt.dto;

import ee.revkassa.persistence.receipt.ReceiptStatusEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class ReceiptDto implements Serializable {
    private Long receiptId;
    // The place in the order receipts are used in; shared with claims and bar purchases, so it has gaps
    private Long position;
    // null member = the payer is not known
    private Long memberId;
    private String memberName;
    // "Perenimi, Eesnimi"; null = not in the register
    private String registerName;
    private Long cityId;
    private String cityName;
    private Long amountCents;
    private String description;
    private LocalDate receiptDate;
    // The member's receipts in the city up to this one; null when the payer is not known
    private Long runningCents;
    // The bar counts: receipts cover purchases and claims in the same order
    private Long unusedCents;
    private ReceiptStatusEnum status;
    private String source;
    private String transactionType;
    private String note;
    private Long version;
}
