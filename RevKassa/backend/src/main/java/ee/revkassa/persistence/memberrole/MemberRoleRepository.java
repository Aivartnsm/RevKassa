package ee.revkassa.persistence.memberrole;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MemberRoleRepository extends JpaRepository<MemberRole, MemberRoleId> {

    @Query("select new ee.revkassa.persistence.memberrole.AssignedRole(mr.id.memberId, r.id, r.name) "
            + "from MemberRole mr join Role r on r.id = mr.id.roleId order by r.name, r.id")
    List<AssignedRole> findAllAssigned();

    @Query("select new ee.revkassa.persistence.memberrole.AssignedRole(mr.id.memberId, r.id, r.name) "
            + "from MemberRole mr join Role r on r.id = mr.id.roleId where mr.id.memberId = :memberId order by r.name, r.id")
    List<AssignedRole> findAssigned(Long memberId);

    // The rights of all the member's roles; the same page may come from several of them
    @Query("select new ee.revkassa.persistence.memberrole.GrantedPermission(key(p), value(p), r.city.id) "
            + "from MemberRole mr join Role r on r.id = mr.id.roleId join r.permissions p where mr.id.memberId = :memberId")
    List<GrantedPermission> findPermissions(Long memberId);

    @Query("select (count(mr) > 0) from MemberRole mr where mr.id.memberId = :memberId")
    boolean hasAnyRole(Long memberId);

    // Inactive members too: they would get the rights back when activated
    @Query("select new ee.revkassa.persistence.memberrole.RoleMemberCount(mr.id.roleId, count(mr)) "
            + "from MemberRole mr group by mr.id.roleId")
    List<RoleMemberCount> countMembersByRole();

    @Query("select count(mr) from MemberRole mr where mr.id.roleId = :roleId")
    long countMembers(Long roleId);

    @Query("select m.displayName from MemberRole mr join Member m on m.id = mr.id.memberId "
            + "where mr.id.roleId = :roleId order by lower(m.displayName), m.id")
    List<String> findMemberNames(Long roleId);
}
