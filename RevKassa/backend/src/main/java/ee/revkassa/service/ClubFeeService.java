package ee.revkassa.service;

import ee.revkassa.controller.admin.membershipfee.dto.ClubFeeDto;
import ee.revkassa.controller.admin.membershipfee.dto.ClubFeeRequestDto;
import ee.revkassa.controller.admin.membershipfee.dto.MembershipFeeDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.clubfee.ClubFee;
import ee.revkassa.persistence.clubfee.ClubFeeRepository;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * The "35€ klubi" fee. Club members pay it every month instead of their level's fee, and take part in every event
 * for 0 €. Every city has its own, paid by the club members whose home city it is; 0 until an admin sets it. The admin
 * changes it from a month on, like the levels' fees.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClubFeeService {

    private final ClubFeeRepository clubFeeRepository;
    private final MemberRepository memberRepository;
    private final OrganisationRepository organisationRepository;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ClubFeeDto getClubFee(Long cityId) {
        return getClubFee(cityResolver.getAdminCity(cityId));
    }

    private ClubFeeDto getClubFee(City city) {
        YearMonth currentMonth = YearMonth.now(clock);
        List<ClubFee> fees = clubFeeRepository.findAllFees(city.getId());
        ClubFeeDto dto = new ClubFeeDto();
        dto.setCurrentAmountCents(fees.stream()
                .filter(fee -> !isAfter(fee, currentMonth))
                .findFirst()
                .map(ClubFee::getAmountCents)
                .orElse(0L));
        dto.setUpcoming(fees.stream()
                .filter(fee -> isAfter(fee, currentMonth))
                .reduce((later, earlier) -> earlier)
                .map(ClubFeeService::toMembershipFeeDto)
                .orElse(null));
        dto.setHistory(fees.stream().map(ClubFeeService::toMembershipFeeDto).toList());
        dto.setMemberCount(memberRepository.countActiveClubMembers(city.getId()));
        return dto;
    }

    /**
     * Saving a month again replaces that row, as long as no club fee has been charged for it. The city's organisation
     * row is locked, so the monthly fee job reads the club fee before or after this change, never in between.
     */
    @Transactional
    public ClubFeeDto saveClubFee(Long cityId, ClubFeeRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        YearMonth month = request.getValidFrom();
        if (month.isBefore(YearMonth.now(clock))) {
            throw new ForbiddenException(Error.FEE_MONTH_PASSED);
        }
        organisationRepository.findForUpdateByCity(city.getId());
        LocalDate validFrom = month.atDay(1);
        if (clubFeeRepository.isMonthCharged(city.getId(), validFrom)) {
            throw new ForbiddenException(Error.FEE_MONTH_ALREADY_CHARGED);
        }
        Member admin = memberRepository.findById(adminId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        ClubFee fee = clubFeeRepository.findByMonth(city.getId(), validFrom).orElseGet(ClubFee::new);
        Long oldAmountCents = fee.getAmountCents();
        fee.setCity(city);
        fee.setValidFrom(validFrom);
        fee.setAmountCents(request.getAmountCents());
        fee.setCreatedBy(admin);
        fee.setCreatedAt(OffsetDateTime.now(clock));
        clubFeeRepository.save(fee);
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.CLUB_FEE_SAVED).city(city).details(new AuditDetails()
                .add("alates", AuditDetails.month(month))
                .changeEuro("summa", oldAmountCents, request.getAmountCents())));
        log.info("Club fee set: cityId={}, validFrom={}, amountCents={}->{}, adminId={}", city.getId(), validFrom,
                oldAmountCents, request.getAmountCents(), adminId);
        return getClubFee(city);
    }

    /**
     * The city's club fee for this month: the latest row starting in or before it, 0 if there is none. Runs in the monthly
     * fee job's transaction and locks the city's organisation row like saveClubFee, so an admin's change for this month
     * waits until the charge is saved, then sees it and is refused.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long feeFor(City city, YearMonth month) {
        organisationRepository.findForUpdateByCity(city.getId());
        return clubFeeRepository.findAmountFor(city.getId(), month.atDay(1)).orElse(0L);
    }

    private static boolean isAfter(ClubFee fee, YearMonth month) {
        return YearMonth.from(fee.getValidFrom()).isAfter(month);
    }

    private static MembershipFeeDto toMembershipFeeDto(ClubFee fee) {
        MembershipFeeDto dto = new MembershipFeeDto();
        dto.setValidFrom(YearMonth.from(fee.getValidFrom()));
        dto.setAmountCents(fee.getAmountCents());
        dto.setCreatedByName(fee.getCreatedBy() == null ? null : fee.getCreatedBy().getDisplayName());
        dto.setCreatedAt(fee.getCreatedAt());
        return dto;
    }
}
