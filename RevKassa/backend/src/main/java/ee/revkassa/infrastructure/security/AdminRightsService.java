package ee.revkassa.infrastructure.security;

import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.memberrole.MemberRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
}
