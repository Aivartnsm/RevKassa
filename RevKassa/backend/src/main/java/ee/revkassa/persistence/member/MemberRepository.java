package ee.revkassa.persistence.member;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    @Query("select m from Member m where m.pinHmac = :pinHmac")
    Optional<Member> findByPinHmac(String pinHmac);

    @Query("select (count(m) > 0) from Member m where m.pinHmac = :pinHmac")
    boolean existsByPinHmac(String pinHmac);

    @Query("select m from Member m where lower(m.email) = lower(:email)")
    Optional<Member> findByEmail(String email);

    // The register does not tell upper and lower case apart
    @Query("select m from Member m where lower(m.registerName) = lower(:registerName)")
    Optional<Member> findByRegisterName(String registerName);

    @Query("select (count(m) > 0) from Member m where m.id = :id and m.active = true")
    boolean isActiveMember(Long id);

    @Query("select (count(m) > 0) from Member m where m.role = ee.revkassa.persistence.member.MemberRoleEnum.ADMIN and m.active = true")
    boolean existsActiveAdmin();

    @Query("select m from Member m where m.role = ee.revkassa.persistence.member.MemberRoleEnum.ADMIN and m.active = true order by m.id")
    List<Member> findActiveAdmins();

    @Query("select (count(m) > 0) from Member m where m.id = :id and m.role = ee.revkassa.persistence.member.MemberRoleEnum.ADMIN and m.active = true")
    boolean isActiveAdmin(Long id);

    // Row locks in id order: two admins removing each other's admin rights at once run one after the other,
    // so the second one sees the first and the last active admin always stays
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.role = ee.revkassa.persistence.member.MemberRoleEnum.ADMIN and m.active = true order by m.id")
    List<Member> findActiveAdminsForUpdate();

    @Query("select m from Member m join fetch m.level join fetch m.homeCity "
            + "left join fetch m.conventCity left join fetch m.residenceCity order by lower(m.displayName), m.id")
    List<Member> findAllMembers();

    @Query("select m from Member m join fetch m.level where m.id in :ids")
    List<Member> findWithLevels(Collection<Long> ids);

    // On the city's list of membership fees: a level that pays them, not resigned, alive (docs/LAEKURI-TABEL.md 7)
    @Query("select m from Member m join fetch m.level where m.homeCity.id = :cityId and m.level.paysDues = true and m.resigned = false "
            + "and m.deceased = false order by lower(coalesce(m.registerName, m.displayName)), m.id")
    List<Member> findDuesPayers(Long cityId);

    // On the city's list of a repart: lives there, whatever the home city and convent are; an exemption's last day still counts (docs/LAEKURI-TABEL.md 8)
    @Query("select m from Member m join fetch m.level where m.residenceCity.id = :cityId and m.level.repartPercent is not null and m.resigned = false and m.deceased = false and m.disciplined = false "
            + "and (m.mainUnit is null or m.mainUnit <> ee.revkassa.persistence.member.MainUnitEnum.ALUMNI) "
            + "and (m.repartExemptUntil is null or m.repartExemptUntil < :date) "
            + "order by lower(coalesce(m.registerName, m.displayName)), m.id")
    List<Member> findRepartPayers(Long cityId, LocalDate date);

    // Would be on a repart's list, perhaps this city's, but where they live is not known
    @Query("select count(m) from Member m where m.residenceCity is null and m.homeCity.id = :cityId and m.level.repartPercent is not null and m.resigned = false and m.deceased = false and m.disciplined = false "
            + "and (m.mainUnit is null or m.mainUnit <> ee.revkassa.persistence.member.MainUnitEnum.ALUMNI) "
            + "and (m.repartExemptUntil is null or m.repartExemptUntil < :date)")
    long countRepartPayersWithoutResidence(Long cityId, LocalDate date);

    // Active members of these levels in the event's city who have no row on the event at all: someone the admin removed (excused) stays out
    @Query("select m from Member m join fetch m.level where m.active = true and m.level.id in :levelIds "
            + "and m.homeCity.id = (select e.city.id from Event e where e.id = :eventId) "
            + "and not exists (select p from EventParticipant p where p.event.id = :eventId and p.member.id = m.id) "
            + "order by m.id")
    List<Member> findMissingMandatory(Long eventId, Collection<Long> levelIds);

    // Row lock: one member's purchases run one after another (same request twice cannot both pass the check).
    // Lock order everywhere: member first, then products in id order
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :memberId")
    Optional<Member> findForUpdate(Long memberId);
}
