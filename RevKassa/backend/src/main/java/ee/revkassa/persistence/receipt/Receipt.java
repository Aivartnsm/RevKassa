package ee.revkassa.persistence.receipt;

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

/**
 * Money counted for a member: a bank transfer, cash, an expense they paid for the city, a set-off. It is not tied to a
 * claim: receipts cover claims in the order of position. What is still unused is calculated in ReceiptRepository.
 */
@Getter
@Setter
@Entity
@Table(name = "receipt")
public class Receipt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    // null = the payer is not known: it changes nobody's balance
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    // Given by the database from the sequence shared by claims, receipts and purchases: a new row is always last
    @Generated
    @Column(name = "position", nullable = false, insertable = false, updatable = false)
    private Long position;

    // Negative = paid back to the member
    @NotNull
    @Column(name = "amount_cents", nullable = false)
    private Long amountCents;

    @Column(name = "description", length = Integer.MAX_VALUE)
    private String description;

    @NotNull
    @Column(name = "receipt_date", nullable = false)
    private LocalDate receiptDate;

    // The name of a ReceiptSource, or any text of an imported row
    @Column(name = "source", length = Integer.MAX_VALUE)
    private String source;

    @Column(name = "transaction_type", length = Integer.MAX_VALUE)
    private String transactionType;

    @Column(name = "note", length = Integer.MAX_VALUE)
    private String note;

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
