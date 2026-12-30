package ee.revkassa.persistence.receiptsource;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ReceiptSourceRepository extends JpaRepository<ReceiptSource, Long> {

    @Query("select s from ReceiptSource s order by s.name, s.id")
    List<ReceiptSource> findAllSources();

    @Query("select s from ReceiptSource s where lower(s.name) = lower(:name)")
    Optional<ReceiptSource> findByName(String name);
}
