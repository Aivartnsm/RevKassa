package ee.revkassa.controller.valve.dto;

import lombok.Data;

import java.io.Serializable;

// A product to count on watch, with the stock the system expects
@Data
public class ValveProductDto implements Serializable {
    private Long productId;
    private String name;
    private String style;
    private Integer stockQty;
}
