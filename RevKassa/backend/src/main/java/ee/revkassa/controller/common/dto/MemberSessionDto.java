package ee.revkassa.controller.common.dto;

import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.persistence.member.MemberRoleEnum;
import lombok.Data;

import java.io.Serializable;

/**
 * Response of POST /api/auth/pin, POST /api/auth/login and GET /api/me.
 */
@Data
public class MemberSessionDto implements Serializable {
    private Long memberId;
    private String displayName;
    private MemberRoleEnum role;
    private Long balanceCents;
    private LoginMethodEnum loginMethod;
    // Whether the menu shows "Valve" (B47): in the tablet's city on a bar tablet, elsewhere in the home city (B52c)
    private Boolean valveAllowed;
    private Long homeCityId;
    // The bar tablet's city when logged in on one (purchases there are always in it); null elsewhere (B52a)
    private Long deviceCityId;
}
