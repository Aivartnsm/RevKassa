package ee.revkassa.controller.admin.role.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * version must be sent back unchanged with an update.
 */
@Data
public class RoleDto implements Serializable {
    private Long roleId;
    private String name;
    // null = every city
    private Long cityId;
    private String cityName;
    // In menu order; a page that is missing is closed
    private List<RolePermissionDto> permissions;
    // Everyone who has the role, inactive members too
    private Long memberCount;
    private Long version;
}
