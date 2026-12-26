package ee.revkassa.controller.common.dto;

import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.persistence.member.MemberRoleEnum;
import java.util.List;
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
    // In the city the member is in: the tablet's on a bar tablet, elsewhere the home city
    private Long balanceCents;
    // Every city the member has a balance in, the home city first, then by name. The home and the current city are
    // always there, also with 0
    private List<CityBalanceDto> balances;
    private LoginMethodEnum loginMethod;
    // Whether the menu shows "Valve" (B47): in the tablet's city on a bar tablet, elsewhere in the home city (B52c)
    private Boolean valveAllowed;
    // The admin pages this session may open, in menu order; empty with a PIN and for a member without roles (B55)
    private List<PermissionDto> permissions;
    private Long homeCityId;
    // The bar tablet's city when logged in on one (purchases there are always in it); null elsewhere (B52a)
    private Long deviceCityId;
}
