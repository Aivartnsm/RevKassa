package ee.revkassa.persistence.sheetimport;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface SheetImportRepository extends JpaRepository<SheetImport, Long> {

    // There is one at most
    @Query("select i from SheetImport i join fetch i.createdBy left join fetch i.parallelEndedBy")
    Optional<SheetImport> findDone();
}
