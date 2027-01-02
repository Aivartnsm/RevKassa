package ee.revkassa.persistence.valvereport;

import ee.revkassa.persistence.product.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * One product of a valve report's beer count, as it was then: never changed, also when the product is renamed, hidden
 * or its stock moves on. Written for every product on the valve page once any of them was counted.
 */
@Getter
@Setter
@Entity
@Table(name = "valve_report_line")
public class ValveReportLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "valve_report_id", nullable = false)
    private ValveReport valveReport;

    // The order of the valve page
    @NotNull
    @Column(name = "position", nullable = false)
    private Integer position;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    // The name on that day
    @NotNull
    @Column(name = "product_name", nullable = false, length = Integer.MAX_VALUE)
    private String productName;

    // The stock before the count; may be negative
    @NotNull
    @Column(name = "expected_qty", nullable = false)
    private Integer expectedQty;

    // null: this product was not counted
    @Column(name = "counted_qty")
    private Integer countedQty;
}
