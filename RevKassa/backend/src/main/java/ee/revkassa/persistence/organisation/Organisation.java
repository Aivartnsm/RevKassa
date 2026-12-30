package ee.revkassa.persistence.organisation;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.OffsetDateTime;

/**
 * One row per city: the payee name and IBAN that members transfer to and invoices show, null until an admin sets them,
 * and the amounts of the membership fee. The row is made together with its city.
 */
@Getter
@Setter
@Entity
@Table(name = "organisation")
public class Organisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    @Column(name = "name", length = Integer.MAX_VALUE)
    private String name;

    // Without spaces, in capitals
    @Column(name = "iban", length = Integer.MAX_VALUE)
    private String iban;

    // The membership fee the treasurer adds for a member of the city (B61)
    @NotNull
    @ColumnDefault("1500")
    @Column(name = "dues_cents", nullable = false)
    private Long duesCents = 1500L;

    // The same for the 30-klubi
    @NotNull
    @ColumnDefault("3000")
    @Column(name = "club_dues_cents", nullable = false)
    private Long clubDuesCents = 3000L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private Member updatedBy;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @NotNull
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

}
