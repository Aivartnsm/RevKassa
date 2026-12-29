package ee.revkassa.service;

import ee.revkassa.controller.admin.membershiplevel.dto.LevelTreasurerDto;
import ee.revkassa.controller.admin.membershiplevel.dto.MembershipLevelCreateRequestDto;
import ee.revkassa.controller.admin.membershiplevel.dto.MembershipLevelDto;
import ee.revkassa.controller.admin.membershiplevel.dto.MembershipLevelUpdateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.membershiplevel.LevelMemberCount;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.membershiplevel.MembershipLevelMapper;
import ee.revkassa.persistence.membershiplevel.MembershipLevelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
 * Membership levels decide the monthly fee and event fees. A level that anything refers to (a member, a fee, a charge,
 * an event) is never deleted, only deactivated: hidden from new choices while its members keep it.
 * At least one level always stays active, because a new member gets the first active one.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MembershipLevelService {

    private final MembershipLevelRepository membershipLevelRepository;
    private final MembershipLevelMapper membershipLevelMapper;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<MembershipLevelDto> getLevels() {
        Map<Long, Long> memberCounts = membershipLevelRepository.countActiveMembersByLevel().stream()
                .collect(Collectors.toMap(LevelMemberCount::levelId, LevelMemberCount::memberCount));
        Set<Long> usedLevelIds = new HashSet<>(membershipLevelRepository.findUsedLevelIds());
        return membershipLevelRepository.findAllLevels().stream()
                .map(level -> toMembershipLevelDto(level, memberCounts.getOrDefault(level.getId(), 0L),
                        !usedLevelIds.contains(level.getId())))
                .toList();
    }

    @Transactional
    public MembershipLevelDto createLevel(MembershipLevelCreateRequestDto request, Long adminId) {
        String name = request.getName().strip();
        validateNameFree(name, null);
        MembershipLevel level = membershipLevelRepository.save(createLevel(name, request.getTreasurer()));
        recordInAuditLog(AuditActionEnum.LEVEL_CREATED, level, adminId, new AuditDetails()
                .add("maksab liikmemaksu", level.getPaysDues())
                .add("reparti osa %", level.getRepartPercent()));
        log.info("Membership level created: levelId={}, adminId={}", level.getId(), adminId);
        return toMembershipLevelDto(level, 0L, true);
    }

    @Transactional
    public MembershipLevelDto updateLevel(Long levelId, MembershipLevelUpdateRequestDto request, Long adminId) {
        MembershipLevel level = getValidLevelBy(levelId);
        String name = request.getName().strip();
        validateNameFree(name, levelId);
        if (level.getActive() && !request.getActive()) {
            validateAnotherActiveLevelExists(level);
        }
        AuditDetails changes = new AuditDetails()
                .change("nimi", level.getName(), name)
                .change("järjekord", level.getSortOrder(), request.getSortOrder())
                .change("aktiivne", level.getActive(), request.getActive());
        if (request.getTreasurer() != null) {
            changes.change("maksab liikmemaksu", level.getPaysDues(), request.getTreasurer().getPaysDues())
                    .change("reparti osa %", level.getRepartPercent(), request.getTreasurer().getRepartPercent());
            applyTreasurerRules(request.getTreasurer(), level);
        }
        membershipLevelMapper.updateMembershipLevel(request, level);
        level.setName(name);
        recordInAuditLog(AuditActionEnum.LEVEL_UPDATED, level, adminId, changes);
        membershipLevelRepository.flush();
        log.info("Membership level updated: levelId={}, sortOrder={}, active={}, adminId={}",
                levelId, level.getSortOrder(), level.getActive(), adminId);
        return toMembershipLevelDto(level, membershipLevelRepository.countActiveMembers(levelId),
                !membershipLevelRepository.isInUse(levelId));
    }

    @Transactional
    public void deleteLevel(Long levelId, Long adminId) {
        MembershipLevel level = getValidLevelBy(levelId);
        if (membershipLevelRepository.isInUse(levelId)) {
            throw new ForbiddenException(Error.LEVEL_IN_USE);
        }
        if (level.getActive()) {
            validateAnotherActiveLevelExists(level);
        }
        membershipLevelRepository.delete(level);
        // No id: the level's row is gone
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.LEVEL_DELETED)
                .target(AuditTargetTypeEnum.MEMBERSHIP_LEVEL, null, level.getName()));
        log.info("Membership level deleted: levelId={}, adminId={}", levelId, adminId);
    }

    // ---- helpers ----

    private void recordInAuditLog(AuditActionEnum action, MembershipLevel level, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.MEMBERSHIP_LEVEL, level.getId(), level.getName())
                .details(details));
    }

    private MembershipLevelDto toMembershipLevelDto(MembershipLevel level, long memberCount, boolean deletable) {
        MembershipLevelDto dto = membershipLevelMapper.toMembershipLevelDto(level);
        dto.setMemberCount(memberCount);
        dto.setDeletable(deletable);
        return dto;
    }

    // Case does not matter, like the unique index on lower(name)
    private void validateNameFree(String name, Long ownLevelId) {
        membershipLevelRepository.findByName(name)
                .filter(other -> !other.getId().equals(ownLevelId))
                .ifPresent(other -> {
                    throw new ForbiddenException(Error.LEVEL_NAME_TAKEN);
                });
    }

    private static void applyTreasurerRules(LevelTreasurerDto treasurer, MembershipLevel level) {
        level.setPaysDues(treasurer.getPaysDues());
        level.setRepartPercent(treasurer.getRepartPercent());
    }

    private MembershipLevel createLevel(String name, LevelTreasurerDto treasurer) {
        MembershipLevel level = new MembershipLevel();
        level.setName(name);
        level.setSortOrder(membershipLevelRepository.findMaxSortOrder() + 1);
        level.setActive(true);
        level.setCreatedAt(OffsetDateTime.now(clock));
        if (treasurer != null) {
            applyTreasurerRules(treasurer, level);
        }
        return level;
    }

    private MembershipLevel getValidLevelBy(Long levelId) {
        return membershipLevelRepository.findById(levelId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Without an active level no member could be added (a new member gets the first active one)
    private void validateAnotherActiveLevelExists(MembershipLevel level) {
        boolean otherActiveLevelExists = membershipLevelRepository.findAllActiveForUpdate().stream()
                .anyMatch(active -> !active.getId().equals(level.getId()));
        if (!otherActiveLevelExists) {
            throw new ForbiddenException(Error.LAST_ACTIVE_LEVEL);
        }
    }
}
