package ee.revkassa.controller.common.dto;

import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * In which cities the member may VIEW or EDIT an admin page. A page that can be edited has both lines, so to know
 * whether something is allowed it is enough to look for its page, level and city.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PermissionDto implements Serializable {
    private AdminPageEnum page;
    private PermissionLevelEnum level;
    // A role for every city (or ADMIN): lists that cover all cities at once are allowed too
    private Boolean allCities;
    // Inactive cities too
    private List<Long> cityIds;
}
