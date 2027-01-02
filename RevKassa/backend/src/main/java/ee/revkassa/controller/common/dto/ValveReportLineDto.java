package ee.revkassa.controller.common.dto;

import lombok.Data;

import java.io.Serializable;

// One product as it was at the time of the count
@Data
public class ValveReportLineDto implements Serializable {
    private Long productId;
    private String name;
    private Integer expectedQty;
    // null: not counted
    private Integer countedQty;
    // counted − expected; null when not counted
    private Integer difference;
}
