package ee.revkassa.persistence.valvereport;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ValveReportRepository extends JpaRepository<ValveReport, Long> {

    @Query("select r from ValveReport r join fetch r.member order by r.createdAt desc, r.id desc")
    Slice<ValveReport> findNewestFirst(Pageable pageable);
}
