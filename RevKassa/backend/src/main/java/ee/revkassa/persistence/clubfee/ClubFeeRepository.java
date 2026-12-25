package ee.revkassa.persistence.clubfee;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ClubFeeRepository extends JpaRepository<ClubFee, Long> {

    // Newest month first
    @Query("select f from ClubFee f left join fetch f.createdBy where f.city.id = :cityId "
            + "order by f.validFrom desc")
    List<ClubFee> findAllFees(Long cityId);

    @Query("select f from ClubFee f where f.city.id = :cityId and f.validFrom = :validFrom")
    Optional<ClubFee> findByMonth(Long cityId, LocalDate validFrom);

    // The city's latest row that has started by this month
    @Query("select f.amountCents from ClubFee f where f.city.id = :cityId and f.validFrom <= :month "
            + "order by f.validFrom desc limit 1")
    Optional<Long> findAmountFor(Long cityId, LocalDate month);

    @Query(value = "select exists (select 1 from membership_charge c where c.city_id = :cityId "
            + "and c.club_fee and c.month = :month)", nativeQuery = true)
    boolean isMonthCharged(Long cityId, LocalDate month);
}
