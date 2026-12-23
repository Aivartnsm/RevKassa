package ee.revkassa.persistence.member;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;

import java.time.OffsetDateTime;

// Only changed columns are written: saving a member form must never write back a stale balance_cents
@DynamicUpdate
@Getter
@Setter
@Entity
@Table(name = "member")
public class Member {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "email", nullable = false, length = Integer.MAX_VALUE)
    private String email;

    @NotNull
    @Column(name = "display_name", nullable = false, length = Integer.MAX_VALUE)
    private String displayName;

    @NotNull
    @Column(name = "pin_hmac", nullable = false, length = Integer.MAX_VALUE)
    private String pinHmac;

    @Column(name = "password_hash", length = Integer.MAX_VALUE)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = Integer.MAX_VALUE)
    private MemberRoleEnum role;

    // Cache of sum(account_entry.amount_cents); changed only by AccountService.post with one SQL update,
    // so this field can be out of date in memory after a posting in the same transaction
    @NotNull
    @ColumnDefault("0")
    @Column(name = "balance_cents", nullable = false)
    private Long balanceCents;

    @NotNull
    @ColumnDefault("true")
    @Column(name = "active", nullable = false)
    private Boolean active;

    @NotNull
    @ColumnDefault("false")
    @Column(name = "fee_exempt", nullable = false)
    private Boolean feeExempt;

    // "35€ klubi": the club fee instead of the level's monthly fee, and every event fee is 0
    @NotNull
    @ColumnDefault("false")
    @Column(name = "flat_fee_club", nullable = false)
    private Boolean flatFeeClub = false;

    @Column(name = "pin_changed_at")
    private OffsetDateTime pinChangedAt;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "level_id", nullable = false)
    private MembershipLevel level;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "home_city_id", nullable = false)
    private City homeCity;


}