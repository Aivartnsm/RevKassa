package ee.revkassa.controller.admin.cash.dto;

import ee.revkassa.persistence.cashmovement.CashMovementTypeEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;

@Data
public class CashMovementDto implements Serializable {
    private Long movementId;
    private CashMovementTypeEnum type;
    // Signed: into the box is positive
    private Long amountCents;
    private String note;
    // For sales and their reversals: the purchase and who bought
    private Long purchaseId;
    private Long buyerId;
    private String buyerName;
    private String createdByName;
    private OffsetDateTime createdAt;
}
