package ee.revkassa.service;

import ee.revkassa.controller.admin.membershipfee.dto.ClubFeeDto;
import ee.revkassa.controller.admin.membershipfee.dto.ClubFeeRequestDto;
import ee.revkassa.controller.admin.membershipfee.dto.MembershipFeeDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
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
 * for 0 €. The admin changes it from a month on, like the levels' fees.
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
    public ClubFeeDto getClubFee() {
        YearMonth currentMonth = YearMonth.now(clock);
        List<ClubFee> fees = clubFeeRepository.findAllFees();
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
        dto.setMemberCount(memberRepository.countActiveClubMembers());
        return dto;
    }

    /**
     * Saving a month again replaces that row, as long as no club fee has been charged for it. The organisation row
     * is locked, so the monthly fee job reads the club fee before or after this change, never in between.
     */
    @Transactional
    public ClubFeeDto saveClubFee(ClubFeeRequestDto request, Long adminId) {
        YearMonth month = request.getValidFrom();
        if (month.isBefore(YearMonth.now(clock))) {
            throw new ForbiddenException(Error.FEE_MONTH_PASSED);
        }
        // Until B52c/B52d give this its own city, the first city's row is the one lock
        organisationRepository.findForUpdateByCity(cityResolver.getAdminCity(null).getId());
        LocalDate validFrom = month.atDay(1);
        if (clubFeeRepository.isMonthCharged(validFrom)) {
            throw new ForbiddenException(Error.FEE_MONTH_ALREADY_CHARGED);
        }
        Member admin = memberRepository.findById(adminId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        ClubFee fee = clubFeeRepository.findByValidFrom(validFrom).orElseGet(ClubFee::new);
        Long oldAmountCents = fee.getAmountCents();
        fee.setValidFrom(validFrom);
        fee.setAmountCents(request.getAmountCents());
        fee.setCreatedBy(admin);
        fee.setCreatedAt(OffsetDateTime.now(clock));
        clubFeeRepository.save(fee);
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.CLUB_FEE_SAVED).details(new AuditDetails()
                .add("alates", AuditDetails.month(month))
                .changeEuro("summa", oldAmountCents, request.getAmountCents())));
        log.info("Club fee set: validFrom={}, amountCents={}->{}, adminId={}", validFrom, oldAmountCents,
                request.getAmountCents(), adminId);
        return getClubFee();
    }

    /**
     * The club fee for this month: the latest row starting in or before it, 0 if there is none. Runs in the monthly
     * fee job's transaction and locks the organisation row like saveClubFee, so an admin's change for this month
     * waits until the charge is saved, then sees it and is refused.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long feeFor(YearMonth month) {
        // Until B52c/B52d give this its own city, the first city's row is the one lock
        organisationRepository.findForUpdateByCity(cityResolver.getAdminCity(null).getId());
        return clubFeeRepository.findAmountFor(month.atDay(1)).orElse(0L);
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
