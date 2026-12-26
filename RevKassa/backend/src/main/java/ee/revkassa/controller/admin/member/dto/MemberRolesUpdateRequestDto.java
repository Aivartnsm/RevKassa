package ee.revkassa.controller.admin.member.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * All the roles the member has from now on; an empty list takes every role away.
 */
@Data
public class MemberRolesUpdateRequestDto implements Serializable {

    @NotNull
    @Size(max = 100)
    private List<@NotNull Long> roleIds;
}
