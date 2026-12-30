package ee.revkassa.infrastructure.security;

import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.memberrole.MemberRoleRepository;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Read from the database for every admin request, not kept in the session: a role given, changed or taken away applies
 * at once. A PIN session never has admin rights, whoever it belongs to.
 */
@Service
@RequiredArgsConstructor
public class AdminRightsService {

    private final MemberRepository memberRepository;
    private final MemberRoleRepository memberRoleRepository;

    public AdminRights rightsOf(MemberPrincipal principal) {
        if (principal.loginMethod() != LoginMethodEnum.PASSWORD) {
            return AdminRights.NONE;
        }
        if (memberRepository.isActiveAdmin(principal.memberId())) {
            return AdminRights.EVERYTHING;
        }
        return new AdminRights(false, memberRoleRepository.findPermissions(principal.memberId()));
    }

    /**
     * For a request that also puts data into a city other than the one AdminPermissionInterceptor checked.
     */
    public void validateMayEdit(MemberPrincipal principal, AdminPageEnum page, Long cityId) {
        if (!rightsOf(principal).allowIn(cityId, List.of(page), PermissionLevelEnum.EDIT)) {
            throw new ForbiddenException(Error.PERMISSION_DENIED);
        }
    }
}
