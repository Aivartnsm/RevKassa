package ee.revkassa.controller.product.dto;

import ee.revkassa.persistence.product.ProductShapeEnum;
import lombok.Data;

import java.io.Serializable;

/**
 * A product in the member's purchase view.
 */
@Data
public class ProductDto implements Serializable {
    private Long id;
    private String name;
    private String style;
    private Integer volumeMl;
    private Long priceCents;
    private Integer stockQty;
    // null = no picture; otherwise put into the picture URL (?v=) so a new picture is fetched again
    private Integer imageVersion;
    private ProductShapeEnum shape;
    private String labelColor;
}
