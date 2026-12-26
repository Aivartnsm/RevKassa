package ee.revkassa.persistence.product;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Query("select p from Product p where p.city.id = :cityId and p.active = true order by p.sortOrder, p.name, p.id")
    List<Product> findActiveProducts(Long cityId);

    // Products for sale at or below their warning level, negative (count them!) first; hidden products are not sold
    @Query("select p from Product p where p.city.id = :cityId and p.active = true and p.stockQty <= p.lowStockThreshold "
            + "order by p.stockQty, lower(p.name), p.id")
    List<Product> findStockToCheck(Long cityId);

    @Query("select p from Product p where p.city.id = :cityId order by p.sortOrder, p.name, p.id")
    List<Product> findAllProducts(Long cityId);

    // Another city's product is left out, as if it did not exist
    @Query("select p from Product p where p.id in :productIds and p.city.id = :cityId")
    List<Product> findAllByIdsInCity(Collection<Long> productIds, Long cityId);

    // One statement, so parallel sales and deliveries cannot overwrite each other; does not change the version
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stockQty = p.stockQty + :quantityDelta where p.id = :productId")
    void addToStock(Long productId, int quantityDelta);

    // Row locks in id order: a sale waits until the stocktake has compared and written; one order avoids deadlocks
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :productIds and p.city.id = :cityId order by p.id")
    List<Product> findAllForUpdate(List<Long> productIds, Long cityId);

    @Query("select count(p) from Product p where p.id in :productIds and p.city.id = :cityId")
    long countByIdsInCity(List<Long> productIds, Long cityId);

    // One statement each: a new picture must not change the product's version, so an open product form can still save
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.imageVersion = coalesce(p.imageVersion, 0) + 1 where p.id = :productId")
    void nextImageVersion(Long productId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.imageVersion = null where p.id = :productId")
    void removeImageVersion(Long productId);

    @Query("select p.stockQty from Product p where p.id = :productId")
    int findStockQty(Long productId);

    @Query("select p.city.id from Product p where p.id = :id")
    Optional<Long> findCityId(Long id);
}
