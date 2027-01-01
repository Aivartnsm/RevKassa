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
 * That the treasurer's sheet was imported. The table holds one row at most (ux_sheet_import_once).
 */
@Getter
@Setter
@Entity
@Table(name = "sheet_import")
public class SheetImport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    // SHA-256 of the file, hex; the file itself is not kept
    @NotNull
    @Column(name = "file_hash", nullable = false, length = Integer.MAX_VALUE)
    private String fileHash;

    @NotNull
    @Column(name = "member_count", nullable = false)
    private Integer memberCount;

    @NotNull
    @Column(name = "claim_count", nullable = false)
    private Integer claimCount;

    @NotNull
    @Column(name = "receipt_count", nullable = false)
    private Integer receiptCount;

    @NotNull
    @Column(name = "difference_count", nullable = false)
    private Integer differenceCount;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private Member createdBy;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    // The sheet is no longer used beside the app: nothing can be compared or taken over any more. Both or neither
    @Column(name = "parallel_ended_at")
    private OffsetDateTime parallelEndedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parallel_ended_by")
    private Member parallelEndedBy;
}
