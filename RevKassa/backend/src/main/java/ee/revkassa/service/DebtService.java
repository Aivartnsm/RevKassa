package ee.revkassa.service;

import ee.revkassa.controller.admin.debt.dto.CityIbanDto;
import ee.revkassa.controller.admin.debt.dto.DebtCommentUpdateRequestDto;
import ee.revkassa.controller.admin.debt.dto.DebtDetailDto;
import ee.revkassa.controller.admin.debt.dto.DebtDto;
import ee.revkassa.controller.admin.debt.dto.DebtOverviewDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.DebtMapper;
import ee.revkassa.persistence.claim.DebtRow;
import ee.revkassa.persistence.member.MainUnitEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Who owes the organisation and how much (docs/LAEKURI-TABEL.md 5), in one city or in all of them added up. A member
 * outside the city asked for does not exist here, so one city's treasurer never reads or changes another city's comments.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DebtService {

    private final ClaimRepository claimRepository;
    private final MemberRepository memberRepository;
    private final OrganisationRepository organisationRepository;
    private final CityResolver cityResolver;
    private final DebtMapper debtMapper;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * @param cityId null = every city
     */
    @Transactional(readOnly = true)
    public DebtOverviewDto getDebts(Long cityId) {
        findValidCity(cityId);
        List<DebtRow> rows = claimRepository.findDebts(null, cityId, true, LocalDate.now(clock));
        List<DebtRow> listed = rows.stream().filter(DebtService::isListed).toList();
        List<DebtRow> debtors = listed.stream().filter(DebtService::owes).toList();
        List<DebtRow> formerDebtors = rows.stream().filter(row -> isFormer(row) && owes(row)).toList();
        return new DebtOverviewDto(
                listed.size(),
                debtors.size(),
                listed.stream().mapToLong(DebtRow::getOpenClaimCount).sum(),
                sumOwed(debtors),
                listed.stream().mapToLong(DebtRow::getOverdueCents).sum(),
                formerDebtors.size(),
                sumOwed(formerDebtors),
                findIbans(cityId),
                debtMapper.toDebtDtos(listed));
    }

    @Transactional(readOnly = true)
    public DebtDetailDto getMemberDebt(Long memberId, Long cityId) {
        findValidCity(cityId);
        return new DebtDetailDto(
                debtMapper.toDebtDto(getValidDebtBy(memberId, cityId)),
                debtMapper.toOpenClaimDtos(claimRepository.findOpenClaims(memberId, cityId, true)),
                debtMapper.toOpenBarMonthDtos(claimRepository.findOpenBarMonths(memberId, cityId, true)));
    }

    /**
     * The texts belong to the member, so every city sees the change.
     */
    @Transactional
    public DebtDto updateComment(Long memberId, Long cityId, DebtCommentUpdateRequestDto request, Long adminId) {
        City city = findValidCity(cityId);
        getValidDebtBy(memberId, cityId);
        Member member = getValidMemberBy(memberId, request.getVersion());
        String agreement = blankToNull(request.getAgreement());
        String comment = blankToNull(request.getComment());
        AuditDetails changes = new AuditDetails()
                .change("kokkulepe", member.getTreasurerAgreement(), agreement)
                .change("laekuri kommentaar", member.getTreasurerComment(), comment);
        member.setTreasurerAgreement(agreement);
        member.setTreasurerComment(comment);
        memberRepository.flush();
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.MEMBER_UPDATED).member(member).details(changes).city(city));
        log.info("Treasurer's comment changed: memberId={}, cityId={}, adminId={}", memberId, cityId, adminId);
        return debtMapper.toDebtDto(getValidDebtBy(memberId, cityId));
    }

    // null = every city
    private City findValidCity(Long cityId) {
        return cityId == null ? null : cityResolver.getValidCityBy(cityId);
    }

    // The active members always; the others, also those without a unit, only when there is something to settle
    private static boolean isListed(DebtRow row) {
        return !isFormer(row)
                && (row.getMainUnit() == MainUnitEnum.ACTIVE || row.getOwedCents() != 0 || row.getOpenClaimCount() > 0);
    }

    private static boolean isFormer(DebtRow row) {
        return row.getResigned() || row.getDeceased();
    }

    private static boolean owes(DebtRow row) {
        return row.getOwedCents() > 0;
    }

    private static long sumOwed(List<DebtRow> rows) {
        return rows.stream().mapToLong(DebtRow::getOwedCents).sum();
    }

    private List<CityIbanDto> findIbans(Long cityId) {
        return organisationRepository.findByCityOrAllActive(cityId).stream()
                .map(organisation -> new CityIbanDto(organisation.getCity().getId(), organisation.getCity().getName(), organisation.getIban()))
                .toList();
    }

    // Anyone who belongs to the city or has rows there, also when nothing is owed any more
    private DebtRow getValidDebtBy(Long memberId, Long cityId) {
        return claimRepository.findDebts(memberId, cityId, true, LocalDate.now(clock)).stream()
                .findFirst()
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // JPA checks the version it loaded itself; this compares the version the treasurer's form was loaded with
    private Member getValidMemberBy(Long memberId, Long version) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (!member.getVersion().equals(version)) {
            throw new ObjectOptimisticLockingFailureException(Member.class, memberId);
        }
        return member;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
