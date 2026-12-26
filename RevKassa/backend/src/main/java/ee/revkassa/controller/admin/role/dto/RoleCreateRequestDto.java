package ee.revkassa.controller.admin.role.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class RoleCreateRequestDto implements Serializable {

    public static final int MAX_NAME_LENGTH = 50;
    public static final int MAX_PERMISSIONS = 50;

    @NotBlank
    @Size(max = MAX_NAME_LENGTH)
    private String name;

    // null = every city
    private Long cityId;

    // Each page at most once; a page that is left out is closed
    @NotEmpty
    @Size(max = MAX_PERMISSIONS)
    private List<@NotNull @Valid RolePermissionDto> permissions;
}
