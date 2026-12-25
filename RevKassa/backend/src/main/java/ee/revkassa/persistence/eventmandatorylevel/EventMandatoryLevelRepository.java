package ee.revkassa.persistence.eventmandatorylevel;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface EventMandatoryLevelRepository extends JpaRepository<EventMandatoryLevel, Long> {

    @Query("select m.level.id from EventMandatoryLevel m where m.event.id = :eventId order by m.level.id")
    List<Long> findLevelIds(Long eventId);

    // The events among these where a member of this level and home city must take part
    @Query("select m.event.id from EventMandatoryLevel m where m.event.id in :eventIds and m.level.id = :levelId "
            + "and m.event.city.id = :homeCityId")
    List<Long> findEventIdsMandatoryFor(Collection<Long> eventIds, Long levelId, Long homeCityId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from EventMandatoryLevel m where m.event.id = :eventId")
    void deleteEventLevels(Long eventId);
}
