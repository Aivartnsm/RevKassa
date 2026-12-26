package ee.revkassa.persistence.role;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    @Query("select distinct r from Role r left join fetch r.city left join fetch r.permissions order by r.name, r.id")
    List<Role> findAllRoles();

    @Query("select r from Role r where lower(r.name) = lower(:name)")
    Optional<Role> findByName(String name);

    // Row locks in id order: a role being given to a member cannot be deleted at the same time
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Role r where r.id in :ids order by r.id")
    List<Role> findForUpdate(Collection<Long> ids);
}
