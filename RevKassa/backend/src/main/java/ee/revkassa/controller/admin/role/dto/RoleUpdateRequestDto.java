package ee.revkassa.controller.admin.role.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * Replaces the whole role: a page that is left out is closed.
 */
@Data
public class RoleUpdateRequestDto implements Serializable {

    @NotBlank
    @Size(max = RoleCreateRequestDto.MAX_NAME_LENGTH)
    private String name;

    // null = every city
    private Long cityId;

    // Each page at most once
    @NotEmpty
    @Size(max = RoleCreateRequestDto.MAX_PERMISSIONS)
    private List<@NotNull @Valid RolePermissionDto> permissions;

    @NotNull
    private Long version;
}
