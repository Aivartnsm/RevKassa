package ee.revkassa.controller.admin.member.dto;

import ee.revkassa.persistence.member.MemberRoleEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * A member as the admin sees and edits it. No PIN or password hash: passwordSet only says whether the member has set
 * a password with their link. version must be sent back unchanged with an update.
 */
@Data
public class AdminMemberDto implements Serializable {
    private Long memberId;
    private String displayName;
    // null = cannot log in with a password and gets no emails
    private String email;
    private MemberRoleEnum role;
    private Boolean active;
    // "30-klubi": the club fee instead of the level's fee, events free
    private Boolean flatFeeClub;
    private Long levelId;
    private String levelName;
    private Long homeCityId;
    private String homeCityName;
    // In the city the admin works in
    private Long balanceCents;
    // The roles an admin gave them (B54), by name; not the built-in role above
    private List<MemberRoleDto> roles;
    // null when the reader has no right to the "Liikmed" page
    private MemberTreasurerDto treasurer;
    // Resigned or deceased; also told to a reader who does not get treasurer, who must not add claims to them unknowingly
    private Boolean former;
    private Boolean passwordSet;
    private OffsetDateTime createdAt;
    private Long version;
}
