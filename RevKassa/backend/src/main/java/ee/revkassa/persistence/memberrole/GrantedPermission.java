package ee.revkassa.persistence.memberrole;

import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;

// One right from one of the member's roles; cityId null = every city
public record GrantedPermission(AdminPageEnum page, PermissionLevelEnum level, Long cityId) {
}
