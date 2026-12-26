package ee.revkassa.persistence.role;

import ee.revkassa.controller.admin.role.dto.RoleDto;
import ee.revkassa.controller.admin.role.dto.RolePermissionDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Mapper(componentModel = "spring")
public interface RoleMapper {

    @Mapping(source = "id", target = "roleId")
    @Mapping(source = "name", target = "name")
    @Mapping(source = "city.id", target = "cityId")
    @Mapping(source = "city.name", target = "cityName")
    @Mapping(source = "permissions", target = "permissions")
    @Mapping(target = "memberCount", ignore = true)
    @Mapping(source = "version", target = "version")
    RoleDto toRoleDto(Role role);

    // In menu order
    default List<RolePermissionDto> toRolePermissionDtos(Map<AdminPageEnum, PermissionLevelEnum> permissions) {
        return new TreeMap<>(permissions).entrySet().stream()
                .map(permission -> new RolePermissionDto(permission.getKey(), permission.getValue()))
                .toList();
    }
}
