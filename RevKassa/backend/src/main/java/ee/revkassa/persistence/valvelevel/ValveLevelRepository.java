package ee.revkassa.persistence.valvelevel;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ValveLevelRepository extends JpaRepository<ValveLevel, ValveLevelId> {

    @Query("select v.id.levelId from ValveLevel v where v.id.cityId = :cityId")
    List<Long> findLevelIds(Long cityId);

    // Clears the persistence context too, so levels saved again afterwards are inserted, not merged into stale ones
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ValveLevel v where v.id.cityId = :cityId")
    void deleteByCity(Long cityId);
}
