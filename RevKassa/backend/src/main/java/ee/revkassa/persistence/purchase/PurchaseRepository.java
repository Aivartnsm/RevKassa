package ee.revkassa.persistence.purchase;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    @Query("select p from Purchase p join fetch p.member where p.requestId = :requestId")
    Optional<Purchase> findByRequestId(UUID requestId);

    // Only the owner's id, so the owner's row can be locked before the purchase itself is read
    @Query("select p.member.id from Purchase p where p.id = :purchaseId")
    Optional<Long> findMemberId(Long purchaseId);

    @Query("select p from Purchase p join fetch p.member where p.city.id = :cityId order by p.createdAt desc, p.id desc")
    List<Purchase> findRecent(Long cityId, Pageable pageable);

    // Every city's when cityId is null
    @Query("select p from Purchase p left join fetch p.reversedBy where p.member.id = :memberId "
            + "and (:cityId is null or p.city.id = :cityId) order by p.createdAt desc, p.id desc")
    Slice<Purchase> findMemberPurchases(Long memberId, Long cityId, Pageable pageable);


    // Paid in cash on the spot and not undone; cityId null = every city
    @Query("select coalesce(sum(p.totalCents), 0) from Purchase p where p.paymentMethod = ee.revkassa.persistence.purchase.PaymentMethodEnum.CASH "
            + "and p.status = ee.revkassa.persistence.purchase.PurchaseStatusEnum.COMPLETED "
            + "and (:cityId is null or p.city.id = :cityId) and p.createdAt >= :from and p.createdAt < :until")
    long sumCash(Long cityId, OffsetDateTime from, OffsetDateTime until);
}
