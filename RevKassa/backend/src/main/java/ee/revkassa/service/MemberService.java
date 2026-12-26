package ee.revkassa.service;

import ee.revkassa.controller.admin.member.dto.AdjustmentCreateRequestDto;
import ee.revkassa.controller.admin.member.dto.AdminMemberDto;
import ee.revkassa.controller.admin.member.dto.MemberCreateRequestDto;
import ee.revkassa.controller.admin.member.dto.MemberCreatedDto;
import ee.revkassa.controller.admin.member.dto.MemberPinDto;
import ee.revkassa.controller.admin.member.dto.MemberRoleDto;
import ee.revkassa.controller.admin.member.dto.MemberRolesUpdateRequestDto;
import ee.revkassa.controller.admin.member.dto.MemberUpdateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.PinService;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberMapper;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberbalance.MemberAmount;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import ee.revkassa.persistence.memberrole.AssignedRole;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.memberrole.MemberRoleId;
import ee.revkassa.persistence.memberrole.MemberRoleRepository;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.membershiplevel.MembershipLevelRepository;
import ee.revkassa.persistence.passwordtoken.PasswordTokenPurposeEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.persistence.role.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Admin actions on members, also by members whose role opens the "Liikmed" page. Members are never deleted (the ledger refers to them): an admin deactivates one instead.
 * The admin never sees or sets a password: a new member gets an invite link by email. A PIN is shown to the admin
 * once, when it is made, and never logged. The balance shown is the one in the city the admin
 * works in; it changes only through the ledger (adjustments here).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final MemberBalanceRepository memberBalanceRepository;
    private final MemberMapper memberMapper;
    private final MembershipLevelRepository membershipLevelRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final RoleRepository roleRepository;
    private final CityResolver cityResolver;
    private final PinService pinService;
    private final PasswordLinkService passwordLinkService;
    private final AccountService accountService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AdminMemberDto> getMembers(Long cityId) {
        City city = cityResolver.getAdminCity(cityId);
        Map<Long, Long> balances = memberBalanceRepository.findCityBalances(city.getId()).stream()
                .collect(Collectors.toMap(MemberAmount::memberId, MemberAmount::balanceCents));
        Map<Long, List<AssignedRole>> roles = memberRoleRepository.findAllAssigned().stream()
                .collect(Collectors.groupingBy(AssignedRole::memberId));
        return memberRepository.findAllMembers().stream()
                .map(member -> toAdminMemberDto(member, balances.getOrDefault(member.getId(), 0L),
                        roles.getOrDefault(member.getId(), List.of())))
                .toList();
    }

    /**
     * Saves the member and emails the invite in one transaction: if the mail server fails, the member is not created
     * (503) and the admin can simply try again.
     */
    @Transactional
    public MemberCreatedDto createMember(MemberCreateRequestDto request, Long adminId) {
        Member admin = getValidMemberBy(adminId);
        validateMayGiveRole(request.getRole(), adminId);
        validateEmailFree(request.getEmail(), null);
        String pin = pinService.generateUniquePin();
        MembershipLevel level = request.getLevelId() == null ? getFirstActiveLevel() : getValidActiveLevelBy(request.getLevelId());
        City homeCity = request.getHomeCityId() == null
                ? cityResolver.getFirstActiveCity() : cityResolver.getValidActiveCityBy(request.getHomeCityId());
        Member member = memberRepository.save(createMember(request, pin, level, homeCity));
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.MEMBER_CREATED).member(member).details(new AuditDetails()
                .add("e-post", member.getEmail())
                .add("roll", roleText(member.getRole()))
                .add("tase", level.getName())
                .add("kodulinn", homeCity.getName())
                .add("liikmemaksust vabastatud", member.getFeeExempt())
                .add("35€ klubi", member.getFlatFeeClub())));
        passwordLinkService.send(member, PasswordTokenPurposeEnum.INVITE, admin);
        log.info("Member created: memberId={}, role={}, adminId={}", member.getId(), member.getRole(), adminId);
        return new MemberCreatedDto(toAdminMemberDto(member, 0, List.of()), pin);
    }

    @Transactional
    public AdminMemberDto updateMember(Long memberId, Long cityId, MemberUpdateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Member member = getValidMemberBy(memberId);
        validateMayManage(member, adminId);
        validateMayGiveRole(request.getRole(), adminId);
        validateVersion(member, request.getVersion());
        validateEmailFree(request.getEmail(), memberId);
        validateAnActiveAdminRemains(member, request);
        MembershipLevel level = getValidLevelForMemberBy(request.getLevelId(), member);
        City homeCity = getValidHomeCityForMemberBy(request.getHomeCityId(), member);
        boolean emailChanged = !member.getEmail().equalsIgnoreCase(request.getEmail());
        AuditDetails changes = describeChanges(member, request, level, homeCity);
        memberMapper.updateMember(request, member);
        if (request.getFlatFeeClub() != null) {
            member.setFlatFeeClub(request.getFlatFeeClub());
        }
        member.setDisplayName(request.getDisplayName().strip());
        member.setLevel(level);
        member.setHomeCity(homeCity);
        if (emailChanged) {
            // A link sent to the old address must not set the password of this account any more
            passwordLinkService.cancelOpenLinks(member);
        }
        memberRepository.flush();
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.MEMBER_UPDATED).member(member).details(changes));
        log.info("Member updated: memberId={}, role={}, active={}, feeExempt={}, levelId={}, emailChanged={}, adminId={}",
                memberId, member.getRole(), member.getActive(), member.getFeeExempt(), level.getId(), emailChanged, adminId);
        return toAdminMemberDto(member, memberBalanceRepository.findBalanceCents(memberId, city.getId()),
                memberRoleRepository.findAssigned(memberId));
    }

    /**
     * The member has exactly these roles afterwards. The built-in member/admin role is not touched, and an admin may
     * have roles too: they only matter once the admin rights are taken away.
     */
    @Transactional
    public AdminMemberDto updateRoles(Long memberId, Long cityId, MemberRolesUpdateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        // One change of a member's roles at a time
        Member member = getValidMemberForUpdateBy(memberId);
        Set<Long> roleIds = new HashSet<>(request.getRoleIds());
        validateRolesExist(roleIds);
        List<AssignedRole> before = memberRoleRepository.findAssigned(memberId);
        replaceRoles(memberId, before, roleIds);
        List<AssignedRole> after = memberRoleRepository.findAssigned(memberId);
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.MEMBER_ROLES_SAVED).member(member)
                .details(new AuditDetails().change("rollid", roleNames(before), roleNames(after))));
        log.info("Member roles saved: memberId={}, roleIds={}, adminId={}", memberId, roleIds, adminId);
        return toAdminMemberDto(member, memberBalanceRepository.findBalanceCents(memberId, city.getId()), after);
    }

    @Transactional
    public void sendInvite(Long memberId, Long adminId) {
        Member member = getValidMemberBy(memberId);
        validateMayManage(member, adminId);
        validateActive(member);
        passwordLinkService.send(member, PasswordTokenPurposeEnum.INVITE, getValidMemberBy(adminId));
    }

    /**
     * The old PIN stops working at once. The new one is returned to show to the admin this one time.
     */
    @Transactional
    public MemberPinDto resetPin(Long memberId, Long adminId) {
        Member member = getValidMemberBy(memberId);
        validateMayManage(member, adminId);
        String pin = pinService.generateUniquePin();
        member.setPinHmac(pinService.hash(pin));
        member.setPinChangedAt(OffsetDateTime.now(clock));
        memberRepository.flush();
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.PIN_RESET).member(member));
        log.info("PIN reset by admin: memberId={}, adminId={}", memberId, adminId);
        return new MemberPinDto(pin);
    }

    // Also for a deactivated member: a former member's debt may still need correcting
    @Transactional
    public AdminMemberDto addAdjustment(Long memberId, Long cityId, AdjustmentCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Member member = getValidMemberForUpdateBy(memberId);
        Member admin = getValidMemberBy(adminId);
        long balanceCents = accountService.post(
                AccountPosting.adjustment(member, city, request.getAmountCents(), request.getNote(), admin));
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.BALANCE_ADJUSTED).member(member).details(new AuditDetails()
                .addEuro("summa", request.getAmountCents())
                .add("märkus", request.getNote()))
                .city(city));
        log.info("Balance adjusted: memberId={}, cityId={}, adminId={}", memberId, city.getId(), adminId);
        return toAdminMemberDto(member, balanceCents, memberRoleRepository.findAssigned(memberId));
    }

    // ---- helpers ----

    private AdminMemberDto toAdminMemberDto(Member member, long balanceCents, List<AssignedRole> roles) {
        AdminMemberDto dto = memberMapper.toAdminMemberDto(member);
        dto.setBalanceCents(balanceCents);
        dto.setRoles(roles.stream().map(role -> new MemberRoleDto(role.roleId(), role.roleName())).toList());
        return dto;
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Someone who manages members through a role must not get more rights that way, e.g. by changing the email of an
    // admin or a treasurer and asking for a new password: accounts with any admin rights are for ADMIN to change
    private void validateMayManage(Member member, Long actorId) {
        boolean hasAdminRights = member.getRole() == MemberRoleEnum.ADMIN || memberRoleRepository.hasAnyRole(member.getId());
        if (hasAdminRights && !memberRepository.isActiveAdmin(actorId)) {
            throw new ForbiddenException(Error.PERMISSION_DENIED);
        }
    }

    private void validateMayGiveRole(MemberRoleEnum role, Long actorId) {
        if (role == MemberRoleEnum.ADMIN && !memberRepository.isActiveAdmin(actorId)) {
            throw new ForbiddenException(Error.PERMISSION_DENIED);
        }
    }

    // Read before the change is applied; only the fields that change are listed
    private static AuditDetails describeChanges(Member member, MemberUpdateRequestDto request, MembershipLevel level,
                                                City homeCity) {
        Boolean flatFeeClub = request.getFlatFeeClub() != null ? request.getFlatFeeClub() : member.getFlatFeeClub();
        return new AuditDetails()
                .change("nimi", member.getDisplayName(), request.getDisplayName().strip())
                .change("e-post", member.getEmail(), request.getEmail())
                .change("roll", roleText(member.getRole()), roleText(request.getRole()))
                .change("aktiivne", member.getActive(), request.getActive())
                .change("liikmemaksust vabastatud", member.getFeeExempt(), request.getFeeExempt())
                .change("35€ klubi", member.getFlatFeeClub(), flatFeeClub)
                .change("tase", member.getLevel().getName(), level.getName())
                .change("kodulinn", member.getHomeCity().getName(), homeCity.getName());
    }

    private static String roleText(MemberRoleEnum role) {
        return role == MemberRoleEnum.ADMIN ? "admin" : "liige";
    }

    // Case does not matter: the email is the login name and the unique index is on lower(email)
    private void validateEmailFree(String email, Long ownMemberId) {
        memberRepository.findByEmail(email)
                .filter(other -> !other.getId().equals(ownMemberId))
                .ifPresent(other -> {
                    throw new ForbiddenException(Error.EMAIL_TAKEN);
                });
    }

    private Member createMember(MemberCreateRequestDto request, String pin, MembershipLevel level, City homeCity) {
        Member member = memberMapper.toMember(request);
        member.setDisplayName(request.getDisplayName().strip());
        member.setPinHmac(pinService.hash(pin));
        member.setActive(true);
        member.setLevel(level);
        member.setHomeCity(homeCity);
        OffsetDateTime now = OffsetDateTime.now(clock);
        member.setPinChangedAt(now);
        member.setCreatedAt(now);
        return member;
    }

    // MembershipLevelService keeps at least one level active
    private MembershipLevel getFirstActiveLevel() {
        return membershipLevelRepository.findAllActive().stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No active membership level: run docs/database/2_create.sql"));
    }

    private MembershipLevel getValidActiveLevelBy(Long levelId) {
        MembershipLevel level = getValidLevelBy(levelId);
        if (!level.getActive()) {
            throw new ForbiddenException(Error.LEVEL_NOT_ACTIVE);
        }
        return level;
    }

    // A deactivated level stays allowed for the members who already have it, so their other fields can still be edited
    private MembershipLevel getValidLevelForMemberBy(Long levelId, Member member) {
        if (levelId.equals(member.getLevel().getId())) {
            return member.getLevel();
        }
        return getValidActiveLevelBy(levelId);
    }

    private MembershipLevel getValidLevelBy(Long levelId) {
        return membershipLevelRepository.findById(levelId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // null keeps the home city; a deactivated city stays allowed for the members who already live there
    private City getValidHomeCityForMemberBy(Long cityId, Member member) {
        if (cityId == null || cityId.equals(member.getHomeCity().getId())) {
            return member.getHomeCity();
        }
        return cityResolver.getValidActiveCityBy(cityId);
    }

    // JPA checks the version it loaded itself; this compares the version the admin's form was loaded with
    private static void validateVersion(Member member, Long requestVersion) {
        if (!member.getVersion().equals(requestVersion)) {
            throw new ObjectOptimisticLockingFailureException(Member.class, member.getId());
        }
    }

    // Without an active admin nobody could manage the app any more (also when an admin demotes themselves)
    private void validateAnActiveAdminRemains(Member member, MemberUpdateRequestDto request) {
        boolean losesAdminRights = request.getRole() != MemberRoleEnum.ADMIN || !request.getActive();
        if (!isActiveAdmin(member) || !losesAdminRights) {
            return;
        }
        boolean otherActiveAdminExists = memberRepository.findActiveAdminsForUpdate().stream()
                .anyMatch(admin -> !admin.getId().equals(member.getId()));
        if (!otherActiveAdminExists) {
            throw new ForbiddenException(Error.LAST_ADMIN);
        }
    }

    private static boolean isActiveAdmin(Member member) {
        return member.getRole() == MemberRoleEnum.ADMIN && member.getActive();
    }

    // Locks them until the change is saved, so none is deleted meanwhile
    private void validateRolesExist(Set<Long> roleIds) {
        List<Role> roles = roleRepository.findForUpdate(roleIds);
        if (roles.size() != roleIds.size()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
    }

    private void replaceRoles(Long memberId, List<AssignedRole> before, Set<Long> roleIds) {
        Set<Long> oldRoleIds = before.stream().map(AssignedRole::roleId).collect(Collectors.toSet());
        memberRoleRepository.deleteAllById(oldRoleIds.stream()
                .filter(roleId -> !roleIds.contains(roleId))
                .map(roleId -> new MemberRoleId(memberId, roleId))
                .toList());
        memberRoleRepository.saveAll(roleIds.stream()
                .filter(roleId -> !oldRoleIds.contains(roleId))
                .map(roleId -> new MemberRole(memberId, roleId))
                .toList());
        memberRoleRepository.flush();
    }

    private static String roleNames(List<AssignedRole> roles) {
        return roles.stream().map(AssignedRole::roleName).collect(Collectors.joining(", "));
    }

    // An inactive member could not use the link anyway
    private static void validateActive(Member member) {
        if (!member.getActive()) {
            throw new ForbiddenException(Error.ACCOUNT_NOT_ACTIVE);
        }
    }

    // The same lock as purchases and payments, so a correction never races them on this member's balance
    private Member getValidMemberForUpdateBy(Long memberId) {
        return memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }
}
