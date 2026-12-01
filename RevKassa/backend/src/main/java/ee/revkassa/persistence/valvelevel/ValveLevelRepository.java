package ee.revkassa.persistence.valvelevel;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ValveLevelRepository extends JpaRepository<ValveLevel, Long> {

    @Query("select v.levelId from ValveLevel v")
    List<Long> findLevelIds();

    // Clears the persistence context too, so levels saved again afterwards are inserted, not merged into stale ones
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ValveLevel v")
    void deleteAllLevels();
}
