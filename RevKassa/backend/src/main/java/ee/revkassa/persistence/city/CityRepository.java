package ee.revkassa.persistence.city;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CityRepository extends JpaRepository<City, Long> {

    @Query("select c from City c order by c.name, c.id")
    List<City> findAllCities();

    @Query("select c from City c where c.active = true order by c.id")
    List<City> findAllActive();

    @Query("select c from City c where c.active = true order by c.name, c.id")
    List<City> findAllActiveByName();

    // Row locks: two admins deactivating the last two active cities at once run one after the other,
    // so the second one sees the first and one active city always stays
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from City c where c.active = true order by c.id")
    List<City> findAllActiveForUpdate();

    @Query("select c from City c where lower(c.name) = lower(:name)")
    Optional<City> findByName(String name);

    @Query("select new ee.revkassa.persistence.city.CityMemberCount(m.homeCity.id, count(m)) "
            + "from Member m where m.active = true group by m.homeCity.id")
    List<CityMemberCount> countActiveMembersByCity();

    @Query("select count(m) from Member m where m.active = true and m.homeCity.id = :cityId")
    long countActiveMembers(Long cityId);

}
