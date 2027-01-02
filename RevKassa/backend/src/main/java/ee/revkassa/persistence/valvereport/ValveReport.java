package ee.revkassa.persistence.valvereport;

import ee.revkassa.persistence.city.City;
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
 * What a member on watch left: notes for the next one, and whether they counted the beer and the cash box. The
 * corrections are STOCKTAKE stock movements and a CORRECTION cash movement written with it; the beer count as it was
 * read is in ValveReportLine.
 */
@Getter
@Setter
@Entity
@Table(name = "valve_report")
public class ValveReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    // Whose bar was watched
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    @Column(name = "note", length = Integer.MAX_VALUE)
    private String note;

    // null: the beer was not counted
    @Column(name = "products_counted")
    private Integer productsCounted;

    // Both null: the cash box was not counted
    @Column(name = "cash_counted_cents")
    private Long cashCountedCents;

    @Column(name = "cash_expected_cents")
    private Long cashExpectedCents;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
