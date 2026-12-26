package ee.revkassa.controller.admin.role.dto;

import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// What a role may do on one admin page. EDIT includes VIEW
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RolePermissionDto implements Serializable {

    @NotNull
    private AdminPageEnum page;

    @NotNull
    private PermissionLevelEnum level;
}
