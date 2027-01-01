package ee.revkassa.persistence.sheetimport;

import ee.revkassa.persistence.member.Member;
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
import org.hibernate.annotations.ColumnDefault;

import java.time.OffsetDateTime;

/**
 * One comparison of the app with a newer treasurer's sheet: only how many differences there were.
 */
@Getter
@Setter
@Entity
@Table(name = "sheet_check")
public class SheetCheck {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    // SHA-256 of the file, hex; the file itself is not kept
    @NotNull
    @Column(name = "file_hash", nullable = false, length = Integer.MAX_VALUE)
    private String fileHash;

    @NotNull
    @Column(name = "only_in_sheet_count", nullable = false)
    private Integer onlyInSheetCount;

    @NotNull
    @Column(name = "only_in_app_count", nullable = false)
    private Integer onlyInAppCount;

    @NotNull
    @Column(name = "changed_count", nullable = false)
    private Integer changedCount;

    // Members whose rows are in another order
    @NotNull
    @Column(name = "order_count", nullable = false)
    private Integer orderCount;

    @NotNull
    @Column(name = "balance_count", nullable = false)
    private Integer balanceCount;

    @NotNull
    @Column(name = "month_count", nullable = false)
    private Integer monthCount;

    // The sheet's "Baar kk-aaaa" rows that are not the app's sum of that month
    @NotNull
    @Column(name = "bar_count", nullable = false)
    private Integer barCount;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private Member createdBy;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public int getDifferenceCount() {
        return onlyInSheetCount + onlyInAppCount + changedCount + orderCount + balanceCount + monthCount + barCount;
    }
}
