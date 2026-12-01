package ee.revkassa.persistence.clubfee;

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

import java.time.LocalDate;
import java.time.OffsetDateTime;

// The "35€ klubi" monthly fee from a month on; club members pay it instead of their level's fee
@Getter
@Setter
@Entity
@Table(name = "club_fee")
public class ClubFee {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "amount_cents", nullable = false)
    private Long amountCents;

    // Always the first day of a month
    @NotNull
    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    // null = the starting row made with the schema
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private Member createdBy;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
