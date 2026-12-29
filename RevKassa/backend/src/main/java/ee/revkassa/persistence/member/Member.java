package ee.revkassa.persistence.member;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDate;
import java.time.OffsetDateTime;

// Only changed columns are written. Balances are not here: they are per city, in MemberBalance
@DynamicUpdate
@Getter
@Setter
@Entity
@Table(name = "member")
public class Member {

    // How an exemption without an end is stored
    public static final LocalDate UNLIMITED = LocalDate.of(9999, 12, 31);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    // null = cannot log in with a password and gets no emails; an admin always has one
    @Column(name = "email", length = Integer.MAX_VALUE)
    private String email;

    @NotNull
    @Column(name = "display_name", nullable = false, length = Integer.MAX_VALUE)
    private String displayName;

    // null = no PIN, cannot log in on a tablet
    @Column(name = "pin_hmac", length = Integer.MAX_VALUE)
    private String pinHmac;

    @Column(name = "password_hash", length = Integer.MAX_VALUE)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = Integer.MAX_VALUE)
    private MemberRoleEnum role;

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

    // ---- the treasurer's data (B56), rules in docs/LAEKURI-TABEL.md ----

    // "Perenimi, Eesnimi" as in the register, unique regardless of case; the treasurer's lists are sorted by it
    @Column(name = "register_name", length = Integer.MAX_VALUE)
    private String registerName;

    @Enumerated(EnumType.STRING)
    @Column(name = "main_unit", length = Integer.MAX_VALUE)
    private MainUnitEnum mainUnit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "convent_city_id")
    private City conventCity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "residence_city_id")
    private City residenceCity;

    // May be true without a date: the date is not always known
    @NotNull
    @ColumnDefault("false")
    @Column(name = "resigned", nullable = false)
    private Boolean resigned = false;

    @Column(name = "resigned_on")
    private LocalDate resignedOn;

    @NotNull
    @ColumnDefault("false")
    @Column(name = "deceased", nullable = false)
    private Boolean deceased = false;

    // The last day the exemption holds; UNLIMITED = no end
    @Column(name = "dues_exempt_until")
    private LocalDate duesExemptUntil;

    @Column(name = "repart_exempt_until")
    private LocalDate repartExemptUntil;

    @Column(name = "treasurer_agreement", length = Integer.MAX_VALUE)
    private String treasurerAgreement;

    @Column(name = "treasurer_comment", length = Integer.MAX_VALUE)
    private String treasurerComment;

    // "Juhtsitud": pays no membership fee
    @NotNull
    @ColumnDefault("false")
    @Column(name = "disciplined", nullable = false)
    private Boolean disciplined = false;

    /**
     * Belongs to the unit now: alive, of that unit and not resigned (LAEKURI-TABEL.md 9).
     */
    public boolean belongsTo(MainUnitEnum unit) {
        return mainUnit == unit && !deceased && !resigned;
    }

    public boolean isDuesExemptOn(LocalDate date) {
        return isExemptOn(duesExemptUntil, date);
    }

    public boolean isRepartExemptOn(LocalDate date) {
        return isExemptOn(repartExemptUntil, date);
    }

    // The last day still counts
    private static boolean isExemptOn(LocalDate until, LocalDate date) {
        return until != null && !date.isAfter(until);
    }
}
