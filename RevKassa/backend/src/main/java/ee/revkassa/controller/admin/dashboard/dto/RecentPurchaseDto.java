package ee.revkassa.controller.admin.dashboard.dto;

import ee.revkassa.persistence.purchase.PaymentMethodEnum;
import ee.revkassa.controller.purchase.dto.PurchaseLineDto;
import ee.revkassa.persistence.purchase.PurchaseStatusEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * One of the latest purchases on the admin's overview ("Viimased ostud"), undone ones included.
 */
@Data
public class RecentPurchaseDto implements Serializable {
    private Long purchaseId;
    private OffsetDateTime createdAt;
    private Long memberId;
    private String memberName;
    private PurchaseStatusEnum status;
    private Long totalCents;
    private PaymentMethodEnum paymentMethod;
    private List<PurchaseLineDto> lines;
}
