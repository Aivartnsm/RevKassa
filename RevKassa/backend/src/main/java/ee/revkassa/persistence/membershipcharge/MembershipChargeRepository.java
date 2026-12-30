package ee.revkassa.persistence.membershipcharge;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MembershipChargeRepository extends JpaRepository<MembershipCharge, Long> {

    @Query("""
            select c from MembershipCharge c join fetch c.member join fetch c.level left join fetch c.waivedBy
            where c.city.id = :cityId and c.month = :month
            order by lower(c.member.displayName), c.id""")
    List<MembershipCharge> findMonthCharges(Long cityId, LocalDate month);

    // Only the member's id, so the member's row can be locked before the charge itself is read
    @Query("select c.member.id from MembershipCharge c where c.id = :chargeId")
    Optional<Long> findMemberId(Long chargeId);

    // The first day of each month with charges in the city, the newest first
    @Query("select distinct c.month from MembershipCharge c where c.city.id = :cityId order by c.month desc")
    List<LocalDate> findMonths(Long cityId);

    @Query("select c.city.id from MembershipCharge c where c.id = :id")
    Optional<Long> findCityId(Long id);
}
