package ee.revkassa.persistence.memberrole;

public record AssignedRole(Long memberId, Long roleId, String roleName) {
}
