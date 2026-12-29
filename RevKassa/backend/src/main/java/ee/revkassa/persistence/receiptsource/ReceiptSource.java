package ee.revkassa.persistence.receiptsource;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

/**
 * A source the treasurer can choose for a receipt. A receipt keeps the source's name as text; a name that is not in
 * this list counts as OTHER.
 */
@Getter
@Setter
@Entity
@Table(name = "receipt_source")
public class ReceiptSource {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "name", nullable = false, length = Integer.MAX_VALUE)
    private String name;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "report_group", nullable = false, length = Integer.MAX_VALUE)
    private ReceiptGroupEnum reportGroup;

    @NotNull
    @ColumnDefault("true")
    @Column(name = "active", nullable = false)
    private Boolean active;

}
