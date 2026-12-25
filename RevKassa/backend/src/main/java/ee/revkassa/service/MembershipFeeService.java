package ee.revkassa.service;

import ee.revkassa.controller.admin.membershipfee.dto.LevelFeeRequestDto;
import ee.revkassa.controller.admin.membershipfee.dto.LevelFeesDto;
import ee.revkassa.controller.admin.membershipfee.dto.MembershipFeesCreateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.membershipfee.MembershipFee;
import ee.revkassa.persistence.membershipfee.MembershipFeeMapper;
import ee.revkassa.persistence.membershipfee.MembershipFeeRepository;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.membershiplevel.MembershipLevelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Monthly fees per city and membership level, kept as a history: a row is a level's fee in the city from its month on,
 * until the level's next row there. Members pay the fees of their home city. When a month is charged (B23), each member's fee is copied to that month's charge, so a later fee change
 * never reprices months already charged: a member who has not paid owes the old fees plus the new ones.
 * Hence a fee can be set or corrected only for a month that has not been charged for that level in
 * the city yet.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MembershipFeeService {

    private final MembershipFeeRepository membershipFeeRepository;
    private final MembershipFeeMapper membershipFeeMapper;
    private final MembershipLevelRepository membershipLevelRepository;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<LevelFeesDto> getFees(Long cityId) {
        return getFees(cityResolver.getAdminCity(cityId));
    }

    /**
     * Saves all the listed levels' fees or none. Saving a month again for a level replaces that row, as long as the
     * month has not been charged for the level.
     */
    @Transactional
    public List<LevelFeesDto> saveFees(Long cityId, MembershipFeesCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        YearMonth month = request.getValidFrom();
        validateNotPast(month);
        Member admin = getValidMemberBy(adminId);
        Map<Long, MembershipLevel> levels = getValidLevelsForUpdateBy(request.getFees());
        LocalDate validFrom = month.atDay(1);
        levels.values().forEach(level -> validateNotCharged(city, level, validFrom));
        OffsetDateTime now = OffsetDateTime.now(clock);
        request.getFees().forEach(levelFee ->
                saveFee(city, levels.get(levelFee.getLevelId()), validFrom, levelFee.getAmountCents(), admin, now));
        recordInAuditLog(city, request, levels, adminId);
        return getFees(city);
    }

    /**
     * The level's fee in the city for this month: its latest row starting in or before the month, 0 if there is none.
     * The monthly fee job (B23) charges this amount.
     */
    @Transactional(readOnly = true)
    public long feeFor(City city, Long levelId, YearMonth month) {
        return membershipFeeRepository.findAmountFor(city.getId(), levelId, month.atDay(1)).orElse(0L);
    }

    // ---- helpers ----

    private List<LevelFeesDto> getFees(City city) {
        YearMonth currentMonth = YearMonth.now(clock);
        Map<Long, List<MembershipFee>> feesByLevelId = membershipFeeRepository.findAllFees(city.getId()).stream()
                .collect(Collectors.groupingBy(fee -> fee.getLevel().getId()));
        return membershipLevelRepository.findAllLevels().stream()
                .map(level -> toLevelFeesDto(level, feesByLevelId.getOrDefault(level.getId(), List.of()), currentMonth))
                .toList();
    }

    // "alates 01.2027; Täisliige 10,00 €; Noorliige 5,00 €"
    private void recordInAuditLog(City city, MembershipFeesCreateRequestDto request, Map<Long, MembershipLevel> levels,
                                  Long adminId) {
        AuditDetails details = new AuditDetails().add("alates", AuditDetails.month(request.getValidFrom()));
        request.getFees().forEach(levelFee ->
                details.addEuro(levels.get(levelFee.getLevelId()).getName(), levelFee.getAmountCents()));
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.LEVEL_FEES_SAVED).city(city).details(details));
    }

    // fees: newest month first
    private LevelFeesDto toLevelFeesDto(MembershipLevel level, List<MembershipFee> fees, YearMonth currentMonth) {
        LevelFeesDto dto = new LevelFeesDto();
        dto.setLevelId(level.getId());
        dto.setName(level.getName());
        dto.setActive(level.getActive());
        dto.setCurrentAmountCents(fees.stream()
                .filter(fee -> !isAfter(fee, currentMonth))
                .findFirst()
                .map(MembershipFee::getAmountCents)
                .orElse(0L));
        dto.setUpcoming(fees.stream()
                .filter(fee -> isAfter(fee, currentMonth))
                .reduce((later, earlier) -> earlier)
                .map(membershipFeeMapper::toMembershipFeeDto)
                .orElse(null));
        dto.setHistory(membershipFeeMapper.toMembershipFeeDtos(fees));
        return dto;
    }

    private static boolean isAfter(MembershipFee fee, YearMonth month) {
        return YearMonth.from(fee.getValidFrom()).isAfter(month);
    }

    private void validateNotPast(YearMonth month) {
        if (month.isBefore(YearMonth.now(clock))) {
            throw new ForbiddenException(Error.FEE_MONTH_PASSED);
        }
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Locked, so a parallel save for the same level waits, and so does the monthly fee job reading its fee
    private Map<Long, MembershipLevel> getValidLevelsForUpdateBy(List<LevelFeeRequestDto> levelFees) {
        List<Long> levelIds = levelFees.stream().map(LevelFeeRequestDto::getLevelId).toList();
        Map<Long, MembershipLevel> levels = membershipLevelRepository.findAllForUpdate(levelIds).stream()
                .collect(Collectors.toMap(MembershipLevel::getId, Function.identity()));
        if (levels.size() != levelIds.size()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
        return levels;
    }

    // Only the current month can have been charged already; its charges keep the amount they were made with
    private void validateNotCharged(City city, MembershipLevel level, LocalDate validFrom) {
        if (membershipFeeRepository.isMonthCharged(city.getId(), level.getId(), validFrom)) {
            throw new ForbiddenException(Error.FEE_MONTH_ALREADY_CHARGED);
        }
    }

    private void saveFee(City city, MembershipLevel level, LocalDate validFrom, long amountCents, Member admin,
                         OffsetDateTime now) {
        MembershipFee fee = membershipFeeRepository.findByLevelAndMonth(city.getId(), level.getId(), validFrom)
                .orElseGet(() -> createFee(city, level, validFrom));
        Long oldAmountCents = fee.getAmountCents();
        fee.setAmountCents(amountCents);
        fee.setCreatedBy(admin);
        fee.setCreatedAt(now);
        membershipFeeRepository.save(fee);
        log.info("Membership fee set: cityId={}, levelId={}, validFrom={}, amountCents={}->{}, adminId={}",
                city.getId(), level.getId(), validFrom, oldAmountCents, amountCents, admin.getId());
    }

    private static MembershipFee createFee(City city, MembershipLevel level, LocalDate validFrom) {
        MembershipFee fee = new MembershipFee();
        fee.setCity(city);
        fee.setLevel(level);
        fee.setValidFrom(validFrom);
        return fee;
    }
}
