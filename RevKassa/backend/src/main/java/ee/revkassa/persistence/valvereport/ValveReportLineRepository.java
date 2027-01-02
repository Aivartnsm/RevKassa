package ee.revkassa.persistence.valvereport;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ValveReportLineRepository extends JpaRepository<ValveReportLine, Long> {

    @Query("select l from ValveReportLine l where l.valveReport.id = :reportId order by l.position")
    List<ValveReportLine> findLinesOf(Long reportId);

    // Only reports with lines; a report whose every count matched has 0
    @Query("select new ee.revkassa.persistence.valvereport.ValveReportDifferences(l.valveReport.id, "
            + "sum(case when l.countedQty <> l.expectedQty then 1 else 0 end)) "
            + "from ValveReportLine l where l.valveReport.id in :reportIds group by l.valveReport.id")
    List<ValveReportDifferences> countDifferences(Collection<Long> reportIds);
}
