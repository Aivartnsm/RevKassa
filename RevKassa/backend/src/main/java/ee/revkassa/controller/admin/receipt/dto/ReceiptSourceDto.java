package ee.revkassa.controller.admin.receipt.dto;

import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import lombok.Data;

import java.io.Serializable;

@Data
public class ReceiptSourceDto implements Serializable {
    private Long sourceId;
    private String name;
    private ReceiptGroupEnum reportGroup;
    private Boolean active;
}
