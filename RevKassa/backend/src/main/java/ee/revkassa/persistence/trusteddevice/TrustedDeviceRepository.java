package ee.revkassa.persistence.trusteddevice;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TrustedDeviceRepository extends JpaRepository<TrustedDevice, Long> {

    @Query("select d from TrustedDevice d where d.tokenHash = :tokenHash and d.revokedAt is null")
    Optional<TrustedDevice> findActiveByTokenHash(String tokenHash);

    // The city's devices, active first, newest first; admins and the city are fetched in the same query (no N+1)
    @Query("""
            select d from TrustedDevice d
            join fetch d.createdBy
            left join fetch d.revokedBy
            join fetch d.city
            where d.city.id = :cityId
            order by d.revokedAt desc nulls first, d.createdAt desc, d.id desc""")
    List<TrustedDevice> findAllForAdmin(Long cityId);

    // Row lock: two admins revoking at once cannot both succeed
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from TrustedDevice d where d.id = :id")
    Optional<TrustedDevice> findForUpdate(Long id);

    @Query("select d.city.id from TrustedDevice d where d.id = :id")
    Optional<Long> findCityId(Long id);
}
