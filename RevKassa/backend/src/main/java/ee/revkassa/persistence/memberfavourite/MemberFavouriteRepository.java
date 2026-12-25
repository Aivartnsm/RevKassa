package ee.revkassa.persistence.memberfavourite;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MemberFavouriteRepository extends JpaRepository<MemberFavourite, MemberFavouriteId> {

    @Query("select f.id.productId from MemberFavourite f where f.id.memberId = :memberId and f.product.city.id = :cityId "
            + "order by f.position")
    List<Long> findProductIds(Long memberId, Long cityId);

    // -1 when the list is empty
    @Query("select coalesce(max(f.position), -1) from MemberFavourite f where f.id.memberId = :memberId")
    int findLastPosition(Long memberId);

    // One statement that runs at once, so the new list can reuse the same positions and products
    @Modifying(flushAutomatically = true)
    @Query("delete from MemberFavourite f where f.id.memberId = :memberId "
            + "and f.id.productId in (select p.id from Product p where p.city.id = :cityId)")
    int deleteByMemberIdInCity(Long memberId, Long cityId);

}
