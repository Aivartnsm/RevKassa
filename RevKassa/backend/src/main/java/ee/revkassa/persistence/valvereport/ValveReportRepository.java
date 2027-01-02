package ee.revkassa.persistence.valvereport;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface ValveReportRepository extends JpaRepository<ValveReport, Long> {

    @Query("select r from ValveReport r join fetch r.member where r.city.id = :cityId "
            + "order by r.createdAt desc, r.id desc")
    Slice<ValveReport> findNewestFirst(Long cityId, Pageable pageable);

    @Query("select r from ValveReport r join fetch r.member where r.id = :reportId and r.city.id = :cityId")
    Optional<ValveReport> findInCity(Long reportId, Long cityId);

    @Query("select r.city.id from ValveReport r where r.id = :id")
    Optional<Long> findCityId(Long id);
}
