package ee.revkassa.infrastructure.security;

import ee.revkassa.persistence.memberrole.GrantedPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;

import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

/**
 * What a session may do on the admin pages: everything (the built-in ADMIN role), or what the member's roles add up to.
 * EDIT includes VIEW.
 */
public record AdminRights(boolean admin, List<GrantedPermission> permissions) {

    public static final AdminRights NONE = new AdminRights(false, List.of());
    public static final AdminRights EVERYTHING = new AdminRights(true, List.of());

    public boolean isEmpty() {
        return !admin && permissions.isEmpty();
    }

    /**
     * @param pages one of them is enough; empty = any page
     */
    public boolean allowIn(Long cityId, Collection<AdminPageEnum> pages, PermissionLevelEnum level) {
        return allow(pages, level, permission -> permission.cityId() == null || permission.cityId().equals(cityId));
    }

    public boolean allowInSomeCity(Collection<AdminPageEnum> pages, PermissionLevelEnum level) {
        return allow(pages, level, permission -> true);
    }

    // Only a role for every city: having each city separately does not cover one that is added later
    public boolean allowInEveryCity(Collection<AdminPageEnum> pages, PermissionLevelEnum level) {
        return allow(pages, level, permission -> permission.cityId() == null);
    }

    private boolean allow(Collection<AdminPageEnum> pages, PermissionLevelEnum level, Predicate<GrantedPermission> inCity) {
        return admin || permissions.stream()
                .filter(permission -> pages.isEmpty() || pages.contains(permission.page()))
                .filter(permission -> permission.level() == PermissionLevelEnum.EDIT || level == PermissionLevelEnum.VIEW)
                .anyMatch(inCity);
    }
}
