package ee.revkassa.persistence.claim;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.Generated;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * What a member owes a city. Receipts cover claims (and bar purchases) in the order of position, the oldest first; what
 * is left, the status and the day it was settled are calculated in ClaimRepository, never stored.
 */
@Getter
@Setter
@Entity
@Table(name = "claim")
public class Claim {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    // Given by the database from the sequence shared by claims, receipts and purchases: a new row is always last
    @Generated
    @Column(name = "position", nullable = false, insertable = false, updatable = false)
    private Long position;

    // Positive = owes; 0 and negative (a correction) are allowed
    @NotNull
    @Column(name = "amount_cents", nullable = false)
    private Long amountCents;

    @NotNull
    @Column(name = "description", nullable = false, length = Integer.MAX_VALUE)
    private String description;

    @NotNull
    @Column(name = "claim_date", nullable = false)
    private LocalDate claimDate;

    @NotNull
    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "source", length = Integer.MAX_VALUE)
    private String source;

    // The treasurer's sheet calls it "Tehinguliik"; imported claims have the month there
    @Column(name = "transaction_type", length = Integer.MAX_VALUE)
    private String transactionType;

    @Column(name = "note", length = Integer.MAX_VALUE)
    private String note;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = Integer.MAX_VALUE)
    private ClaimTypeEnum type;

    // Claims added together (a shared cost, one month's fees) carry the same id
    @Column(name = "batch_id")
    private UUID batchId;

    // null = written by the app itself (monthly fee job)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private Member createdBy;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @NotNull
    @Version
    @ColumnDefault("0")
    @Column(name = "version", nullable = false)
    private Long version;

    // Deleted rows stay for the history but count nowhere
    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deleted_by")
    private Member deletedBy;

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
