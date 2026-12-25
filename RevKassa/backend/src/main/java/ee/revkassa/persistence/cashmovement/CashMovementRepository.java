package ee.revkassa.persistence.cashmovement;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CashMovementRepository extends JpaRepository<CashMovement, Long> {

    @Query("select coalesce(sum(c.amountCents), 0) from CashMovement c where c.city.id = :cityId")
    long findBalanceCents(Long cityId);

    @Query("select c from CashMovement c join fetch c.createdBy left join fetch c.purchase p left join fetch p.member "
            + "where c.city.id = :cityId order by c.createdAt desc, c.id desc")
    Slice<CashMovement> findNewestFirst(Long cityId, Pageable pageable);
}
