package ee.revkassa.service;

import ee.revkassa.controller.admin.membershipfee.dto.ChargeWaiveRequestDto;
import ee.revkassa.controller.admin.membershipfee.dto.MembershipChargeDto;
import ee.revkassa.controller.admin.membershipfee.dto.MonthChargesDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.membershipcharge.MembershipChargeMapper;
import ee.revkassa.persistence.membershipcharge.MembershipChargeRepository;
import ee.revkassa.persistence.membershipcharge.MembershipChargeStatusEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * The monthly fees the app charged by itself until B61; now the treasurer adds them (DuesService). The old ones stay for
 * the history. An admin may still waive one with a note (B24): the charge stays as WAIVED, and a MEMBERSHIP_FEE_WAIVER
 * row gives back what is left of the fee's claim (the treasurer may have changed or deleted it).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MembershipChargeService {

    private final MembershipChargeRepository membershipChargeRepository;
    private final MembershipChargeMapper membershipChargeMapper;
    private final MemberRepository memberRepository;
    private final AccountService accountService;
    private final ClaimRecorder claimRecorder;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * @param month null = the newest month with charges, or the current one
     */
    @Transactional(readOnly = true)
    public MonthChargesDto getMonthCharges(Long cityId, YearMonth month) {
        City city = cityResolver.getAdminCity(cityId);
        List<YearMonth> months = membershipChargeRepository.findMonths(city.getId()).stream().map(YearMonth::from).toList();
        YearMonth shownMonth = month != null ? month : months.stream().findFirst().orElseGet(() -> YearMonth.now(clock));
        List<MembershipCharge> charges = membershipChargeRepository.findMonthCharges(city.getId(), shownMonth.atDay(1));
        MonthChargesDto dto = new MonthChargesDto();
        dto.setMonth(shownMonth);
        dto.setMonths(months);
        dto.setCharges(membershipChargeMapper.toMembershipChargeDtos(charges));
        dto.setChargedCount(countWith(charges, MembershipChargeStatusEnum.CHARGED));
        dto.setChargedTotalCents(totalWith(charges, MembershipChargeStatusEnum.CHARGED));
        dto.setWaivedCount(countWith(charges, MembershipChargeStatusEnum.WAIVED));
        dto.setWaivedTotalCents(totalWith(charges, MembershipChargeStatusEnum.WAIVED));
        return dto;
    }

    /**
     * Any month, also for an inactive member. Final: an undo would be a manual adjustment.
     */
    @Transactional
    public MembershipChargeDto waiveCharge(Long chargeId, ChargeWaiveRequestDto request, Long adminId) {
        Member member = getValidMemberForUpdateBy(getValidMemberIdBy(chargeId));
        Member admin = getValidMemberBy(adminId);
        MembershipCharge charge = getValidChargedChargeBy(chargeId);
        String note = request.getNote().strip();
        markWaived(charge, admin, note);
        long givenBackCents = claimRecorder.leftOf(charge);
        if (givenBackCents > 0) {
            accountService.post(AccountPosting.membershipFeeWaiver(charge, givenBackCents, note, admin));
        }
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.MEMBERSHIP_CHARGE_WAIVED).member(member)
                .city(charge.getCity())
                .details(new AuditDetails()
                        .add("kuu", AuditDetails.month(YearMonth.from(charge.getMonth())))
                        .addEuro("summa", charge.getAmountCents())
                        .addEuro("tagasi", givenBackCents == charge.getAmountCents() ? null : givenBackCents)
                        .add("põhjus", note)));
        log.info("Membership fee waived: chargeId={}, memberId={}, adminId={}", chargeId, member.getId(), adminId);
        return membershipChargeMapper.toMembershipChargeDto(charge);
    }

    // ---- helpers ----

    // Lock order as everywhere: the member's row first
    private Member getValidMemberForUpdateBy(Long memberId) {
        return memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private static long countWith(List<MembershipCharge> charges, MembershipChargeStatusEnum status) {
        return charges.stream().filter(charge -> charge.getStatus() == status).count();
    }

    private static long totalWith(List<MembershipCharge> charges, MembershipChargeStatusEnum status) {
        return charges.stream()
                .filter(charge -> charge.getStatus() == status)
                .mapToLong(MembershipCharge::getAmountCents)
                .sum();
    }

    private Long getValidMemberIdBy(Long chargeId) {
        return membershipChargeRepository.findMemberId(chargeId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Read after the member's row is locked: a parallel waiver of the same charge has finished by now
    private MembershipCharge getValidChargedChargeBy(Long chargeId) {
        MembershipCharge charge = membershipChargeRepository.findById(chargeId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (charge.getStatus() != MembershipChargeStatusEnum.CHARGED) {
            throw new ForbiddenException(Error.FEE_ALREADY_WAIVED);
        }
        return charge;
    }

    private void markWaived(MembershipCharge charge, Member admin, String note) {
        charge.setStatus(MembershipChargeStatusEnum.WAIVED);
        charge.setWaivedBy(admin);
        charge.setWaivedAt(OffsetDateTime.now(clock));
        charge.setWaiveNote(note);
    }
}
