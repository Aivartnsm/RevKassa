package ee.revkassa.persistence.auditlog;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    /**
     * from and until are always given (the service widens a missing one). Each by* flag switches its filter on;
     * PostgreSQL cannot type a null parameter in "is null", so nulls are not used for that. pattern is a lower-case
     * "%text%" over the names and the details, with \ as the escape character.
     */
    @Query("""
            select a from AuditLog a
            where a.createdAt >= :from and a.createdAt < :until
              and (:byCity = false or a.city.id = :cityId)
              and (:byActor = false or a.actor.id = :actorId)
              and (:byCategory = false or a.category = :category)
              and (:bySearch = false
                   or lower(a.actorName) like :pattern escape '\\'
                   or lower(a.targetName) like :pattern escape '\\'
                   or lower(a.details) like :pattern escape '\\')
            order by a.createdAt desc, a.id desc
            """)
    Slice<AuditLog> findNewestFirst(OffsetDateTime from, OffsetDateTime until,
                                    boolean byCity, Long cityId,
                                    boolean byActor, Long actorId,
                                    boolean byCategory, AuditCategoryEnum category,
                                    boolean bySearch, String pattern, Pageable pageable);
}
