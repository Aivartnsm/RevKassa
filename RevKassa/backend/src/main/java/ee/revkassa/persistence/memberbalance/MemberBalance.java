package ee.revkassa.persistence.memberbalance;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * A member's balance in one city: a cache of the sum of their account_entry rows there. Only AccountService.post
 * changes it, with one SQL statement, so it is read with queries and never saved as an entity. No row means 0.
 */
@Getter
@Setter
@Entity
@Table(name = "member_balance")
public class MemberBalance {

    @EmbeddedId
    private MemberBalanceId id;

    @MapsId("memberId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @MapsId("cityId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    // Negative = the member owes the city
    @NotNull
    @Column(name = "balance_cents", nullable = false)
    private Long balanceCents;
}
