package ee.revkassa.controller.admin.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemberRoleDto implements Serializable {
    private Long roleId;
    private String name;
}
