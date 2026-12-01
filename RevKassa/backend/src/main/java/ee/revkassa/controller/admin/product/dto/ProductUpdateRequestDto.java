package ee.revkassa.controller.admin.product.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ee.revkassa.persistence.product.ProductShapeEnum;
import lombok.Data;

import java.io.Serializable;

/**
 * Stock is not here: it changes only with deliveries, stock counts and sales (stock ledger).
 */
@Data
public class ProductUpdateRequestDto implements Serializable {

    @NotBlank
    @Size(max = 100)
    private String name;

    @Size(max = 50)
    private String style;

    @Positive
    @Max(10_000)
    private Integer volumeMl;

    @NotNull
    @Positive
    private Long priceCents;

    // Purchase price for the margin in the sales report; optional, admin only
    @PositiveOrZero
    private Long costCents;

    @NotNull
    @PositiveOrZero
    @Max(10_000)
    private Integer lowStockThreshold;

    @NotNull
    @PositiveOrZero
    @Max(10_000)
    private Integer sortOrder;

    @NotNull
    private Boolean active;

    // Missing on create: from the volume (500 ml and up a bottle, else a can); on update: stays as it was
    private ProductShapeEnum shape;

    // "#2D56A8"; missing or empty = no colour (grey label)
    @Pattern(regexp = "^(#[0-9A-Fa-f]{6})?$")
    private String labelColor;

    // The version the admin loaded; an older one means someone else saved in between (409)
    @NotNull
    private Long version;
}
