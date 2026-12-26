package ee.revkassa.persistence.memberrole;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// A role a member has; the rights of all their roles add up
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "member_role")
public class MemberRole {

    @EmbeddedId
    private MemberRoleId id;

    public MemberRole(Long memberId, Long roleId) {
        this.id = new MemberRoleId(memberId, roleId);
    }
}
