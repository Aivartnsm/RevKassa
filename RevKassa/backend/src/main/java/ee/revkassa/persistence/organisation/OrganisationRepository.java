package ee.revkassa.persistence.organisation;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface OrganisationRepository extends JpaRepository<Organisation, Integer> {

    @Query("select o from Organisation o where o.city.id = :cityId")
    Optional<Organisation> findByCity(Long cityId);

    // Row lock on the city's row: invoices are numbered one after another and cash box changes run one at a time
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Organisation o where o.city.id = :cityId")
    Optional<Organisation> findForUpdateByCity(Long cityId);

    // The organisation's name for email footers: the first city's (all cities belong to the one organisation)
    @Query("select o.name from Organisation o where o.name is not null order by o.city.id")
    List<String> findNames();
}
