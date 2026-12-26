package ee.revkassa.service;

import ee.revkassa.controller.admin.role.dto.RoleCreateRequestDto;
import ee.revkassa.controller.admin.role.dto.RoleDto;
import ee.revkassa.controller.admin.role.dto.RolePermissionDto;
import ee.revkassa.controller.admin.role.dto.RoleUpdateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.memberrole.MemberRoleRepository;
import ee.revkassa.persistence.memberrole.RoleMemberCount;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.persistence.role.RoleMapper;
import ee.revkassa.persistence.role.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Roles an admin makes: which admin pages their members may see or edit, in one city or in all of them. Every change is
 * logged with the rights before and after. Giving a role to a member is in {@link MemberService}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleService {

    private static final String ALL_CITIES = "kõik linnad";

    private final RoleRepository roleRepository;
    private final RoleMapper roleMapper;
    private final MemberRoleRepository memberRoleRepository;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<RoleDto> getRoles() {
        Map<Long, Long> memberCounts = memberRoleRepository.countMembersByRole().stream()
                .collect(Collectors.toMap(RoleMemberCount::roleId, RoleMemberCount::memberCount));
        return roleRepository.findAllRoles().stream()
                .map(role -> toRoleDto(role, memberCounts.getOrDefault(role.getId(), 0L)))
                .toList();
    }

    @Transactional
    public RoleDto createRole(RoleCreateRequestDto request, Long adminId) {
        String name = request.getName().strip();
        validateNameFree(name, null);
        Map<AdminPageEnum, PermissionLevelEnum> permissions = toPermissionMap(request.getPermissions());
        City city = request.getCityId() == null ? null : cityResolver.getValidActiveCityBy(request.getCityId());
        Role role = roleRepository.save(createRole(name, city, permissions));
        recordInAuditLog(AuditActionEnum.ROLE_CREATED, role.getId(), role, adminId,
                describePermissionChanges(new AuditDetails().add("linn", cityText(city)), Map.of(), permissions));
        roleRepository.flush();
        log.info("Role created: roleId={}, adminId={}", role.getId(), adminId);
        return toRoleDto(role, 0L);
    }

    /**
     * Takes effect for every member who has the role.
     */
    @Transactional
    public RoleDto updateRole(Long roleId, RoleUpdateRequestDto request, Long adminId) {
        Role role = getValidRoleBy(roleId);
        validateVersion(role, request.getVersion());
        String name = request.getName().strip();
        validateNameFree(name, roleId);
        Map<AdminPageEnum, PermissionLevelEnum> permissions = toPermissionMap(request.getPermissions());
        City city = getValidCityForRoleBy(request.getCityId(), role);
        AuditDetails changes = describePermissionChanges(new AuditDetails()
                .change("nimi", role.getName(), name)
                .change("linn", cityText(role.getCity()), cityText(city)), role.getPermissions(), permissions);
        role.setName(name);
        role.setCity(city);
        role.getPermissions().keySet().retainAll(permissions.keySet());
        role.getPermissions().putAll(permissions);
        recordInAuditLog(AuditActionEnum.ROLE_UPDATED, roleId, role, adminId, changes);
        roleRepository.flush();
        log.info("Role updated: roleId={}, adminId={}", roleId, adminId);
        return toRoleDto(role, memberRoleRepository.countMembers(roleId));
    }

    /**
     * Also a role in use: its members lose it (the frontend asks first). The log keeps who they were.
     */
    @Transactional
    public void deleteRole(Long roleId, Long adminId) {
        Role role = getValidRoleForUpdateBy(roleId);
        List<String> memberNames = memberRoleRepository.findMemberNames(roleId);
        AuditDetails details = new AuditDetails();
        if (!memberNames.isEmpty()) {
            details.add("liikmeid", memberNames.size()).add("kellel oli", String.join(", ", memberNames));
        }
        // The members' rows go with it (ON DELETE CASCADE)
        roleRepository.delete(role);
        // No id: the role's row is gone
        recordInAuditLog(AuditActionEnum.ROLE_DELETED, null, role, adminId, details);
        roleRepository.flush();
        log.info("Role deleted: roleId={}, memberCount={}, adminId={}", roleId, memberNames.size(), adminId);
    }

    // ---- helpers ----

    private RoleDto toRoleDto(Role role, long memberCount) {
        RoleDto dto = roleMapper.toRoleDto(role);
        dto.setMemberCount(memberCount);
        return dto;
    }

    // Case does not matter, like the unique index on lower(name)
    private void validateNameFree(String name, Long ownRoleId) {
        roleRepository.findByName(name)
                .filter(other -> !other.getId().equals(ownRoleId))
                .ifPresent(other -> {
                    throw new ForbiddenException(Error.ROLE_NAME_TAKEN);
                });
    }

    // The same page twice could mean two different levels: refused rather than guessed
    private static Map<AdminPageEnum, PermissionLevelEnum> toPermissionMap(List<RolePermissionDto> permissions) {
        Map<AdminPageEnum, PermissionLevelEnum> levels = new EnumMap<>(AdminPageEnum.class);
        for (RolePermissionDto permission : permissions) {
            if (levels.put(permission.getPage(), permission.getLevel()) != null) {
                throw new BadRequestException(Error.ROLE_PAGE_REPEATED);
            }
        }
        return levels;
    }

    private Role createRole(String name, City city, Map<AdminPageEnum, PermissionLevelEnum> permissions) {
        Role role = new Role();
        role.setName(name);
        role.setCity(city);
        role.setPermissions(permissions);
        role.setCreatedAt(OffsetDateTime.now(clock));
        return role;
    }

    private static String cityText(City city) {
        return city == null ? ALL_CITIES : city.getName();
    }

    // e.g. "Maksed vaatab → muudab; Kassa – → vaatab"
    private static AuditDetails describePermissionChanges(AuditDetails details, Map<AdminPageEnum, PermissionLevelEnum> before,
                                                          Map<AdminPageEnum, PermissionLevelEnum> after) {
        for (AdminPageEnum page : AdminPageEnum.values()) {
            details.change(page.getEstonianName(), levelText(before.get(page)), levelText(after.get(page)));
        }
        return details;
    }

    private static String levelText(PermissionLevelEnum level) {
        return level == null ? null : level.getEstonianName();
    }

    private void recordInAuditLog(AuditActionEnum action, Long targetId, Role role, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.ROLE, targetId, role.getName())
                .details(details)
                .city(role.getCity()));
    }

    private Role getValidRoleBy(Long roleId) {
        return roleRepository.findById(roleId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // JPA checks the version it loaded itself; this compares the version the admin's form was loaded with
    private static void validateVersion(Role role, Long requestVersion) {
        if (!role.getVersion().equals(requestVersion)) {
            throw new ObjectOptimisticLockingFailureException(Role.class, role.getId());
        }
    }

    // A deactivated city stays allowed for the role that already has it, so its other fields can still be edited
    private City getValidCityForRoleBy(Long cityId, Role role) {
        if (cityId == null) {
            return null;
        }
        if (role.getCity() != null && cityId.equals(role.getCity().getId())) {
            return role.getCity();
        }
        return cityResolver.getValidActiveCityBy(cityId);
    }

    private Role getValidRoleForUpdateBy(Long roleId) {
        return roleRepository.findForUpdate(List.of(roleId)).stream()
                .findFirst()
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }
}
