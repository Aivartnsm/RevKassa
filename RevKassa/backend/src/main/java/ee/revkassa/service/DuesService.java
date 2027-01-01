package ee.revkassa.service;

import ee.revkassa.controller.admin.dues.dto.DuesCreateRequestDto;
import ee.revkassa.controller.admin.dues.dto.DuesCreateResponseDto;
import ee.revkassa.controller.admin.dues.dto.DuesListDto;
import ee.revkassa.controller.admin.dues.dto.DuesRowDto;
import ee.revkassa.controller.admin.dues.dto.DuesRowRequestDto;
import ee.revkassa.controller.admin.dues.dto.DuesSettingsDto;
import ee.revkassa.controller.admin.dues.dto.DuesSettingsUpdateRequestDto;
import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ConflictException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The membership fee: the treasurer looks through the list of one city's members and adds the fees as claims
 * (docs/LAEKURI-TABEL.md 7). Nothing is ever charged by the app itself.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DuesService {

    private static final String DUES = "Liikmemaks";
    private static final String CLUB_DUES = "30 klubi liikmemaks";
    private static final List<String> LOWER_CASE_DESCRIPTIONS = List.of(DUES.toLowerCase(), CLUB_DUES.toLowerCase());
    private static final DateTimeFormatter SOURCE_FORMAT = DateTimeFormatter.ofPattern("'Lisatud 'dd.MM");

    private final MemberRepository memberRepository;
    private final OrganisationRepository organisationRepository;
    private final ClaimRepository claimRepository;
    private final ClaimService claimService;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final RevkassaProperties properties;
    private final Clock clock;

    /**
     * @param date the claims' date, null = the first day of this month; exemptions are looked at on that day
     */
    @Transactional(readOnly = true)
    public DuesListDto getDues(Long cityId, LocalDate date) {
        City city = cityResolver.getAdminCity(cityId);
        LocalDate claimDate = date != null ? date : YearMonth.now(clock).atDay(1);
        Organisation organisation = getValidOrganisationBy(city);
        Set<Long> membersWithDues = findMembersWithDues(city, claimDate);
        return new DuesListDto(claimDate, claimDate.plusDays(properties.claim().dueDays()), toSettingsDto(organisation),
                membersWithDues.size(), createRows(city, organisation, claimDate, membersWithDues));
    }

    /**
     * Adds the rows the treasurer confirmed, all or none, in the order of the list. The amounts are worked out again: when
     * one differs from what the treasurer saw, nothing is added. The city's organisation row is locked, so a second click
     * waits, finds the fees of the first one and is refused.
     */
    @Transactional
    public DuesCreateResponseDto addDues(Long cityId, DuesCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Organisation organisation = getValidOrganisationForUpdateBy(city);
        Set<Long> membersWithDues = findMembersWithDues(city, request.getDate());
        validateNotAddedYet(membersWithDues, request.isRepeatConfirmed());
        List<DuesRowDto> rows = findConfirmedRows(createRows(city, organisation, request.getDate(), membersWithDues), request.getRows());
        String source = SOURCE_FORMAT.format(LocalDate.now(clock));
        UUID batchId = rows.size() > 1 ? UUID.randomUUID() : null;
        rows.forEach(row -> claimService.addClaim(new ClaimData(row.getMemberId(), city.getId(), row.getAmountCents(), row.getDescription(),
                request.getDate(), null, source, null, null), ClaimTypeEnum.DUES, batchId, adminId));
        long totalCents = rows.stream().mapToLong(DuesRowDto::getAmountCents).sum();
        log.info("Membership fees added: cityId={}, date={}, count={}, adminId={}", city.getId(), request.getDate(), rows.size(), adminId);
        return new DuesCreateResponseDto(rows.size(), totalCents, source);
    }

    @Transactional(readOnly = true)
    public DuesSettingsDto getSettings(Long cityId) {
        return toSettingsDto(getValidOrganisationBy(cityResolver.getAdminCity(cityId)));
    }

    /**
     * For the fees added from now on; claims already made keep their amounts.
     */
    @Transactional
    public DuesSettingsDto updateSettings(Long cityId, DuesSettingsUpdateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Organisation organisation = getValidOrganisationForUpdateBy(city);
        validateVersion(organisation, request.getVersion());
        AuditDetails changes = new AuditDetails()
                .changeEuro("liikmemaks", organisation.getDuesCents(), request.getDuesCents())
                .changeEuro("30-klubi liikmemaks", organisation.getClubDuesCents(), request.getClubDuesCents());
        organisation.setDuesCents(request.getDuesCents());
        organisation.setClubDuesCents(request.getClubDuesCents());
        organisationRepository.flush();
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.DUES_SETTINGS_SAVED).city(city).details(changes));
        log.info("Membership fee amounts changed: cityId={}, adminId={}", city.getId(), adminId);
        return toSettingsDto(organisation);
    }

    // In the calendar month of the date
    private Set<Long> findMembersWithDues(City city, LocalDate date) {
        YearMonth month = YearMonth.from(date);
        return claimRepository.findMembersWithDues(city.getId(), month.atDay(1), month.plusMonths(1).atDay(1), LOWER_CASE_DESCRIPTIONS);
    }

    private List<DuesRowDto> createRows(City city, Organisation organisation, LocalDate date, Set<Long> membersWithDues) {
        return memberRepository.findDuesPayers(city.getId()).stream()
                .map(member -> createRow(member, organisation, date, membersWithDues.contains(member.getId())))
                .toList();
    }

    private static DuesRowDto createRow(Member member, Organisation organisation, LocalDate date, boolean alreadyAdded) {
        DuesReasonEnum reason = findReason(member, date);
        boolean paysClubDues = reason == null && member.getFlatFeeClub();
        DuesRowDto row = new DuesRowDto();
        row.setMemberId(member.getId());
        row.setMemberName(member.getDisplayName());
        row.setRegisterName(member.getRegisterName());
        row.setLevelName(member.getLevel().getName());
        row.setActive(member.getActive());
        row.setDescription(paysClubDues ? CLUB_DUES : DUES);
        row.setAmountCents(reason != null ? 0 : paysClubDues ? organisation.getClubDuesCents() : organisation.getDuesCents());
        row.setReason(reason);
        row.setExemptUntil(reason == DuesReasonEnum.EXEMPT ? member.getDuesExemptUntil() : null);
        row.setAlreadyAdded(alreadyAdded);
        return row;
    }

    // null = pays
    private static DuesReasonEnum findReason(Member member, LocalDate date) {
        if (member.getDisciplined()) {
            return DuesReasonEnum.DISCIPLINED;
        }
        return member.isDuesExemptOn(date) ? DuesReasonEnum.EXEMPT : null;
    }

    // Someone who is no longer on the list or pays another amount now (also nothing) means the treasurer saw an old list
    private static List<DuesRowDto> findConfirmedRows(List<DuesRowDto> rows, List<DuesRowRequestDto> confirmed) {
        Map<Long, DuesRowRequestDto> confirmedByMemberId = confirmed.stream()
                .collect(Collectors.toMap(DuesRowRequestDto::getMemberId, Function.identity()));
        List<DuesRowDto> confirmedRows = rows.stream()
                .filter(row -> confirmedByMemberId.containsKey(row.getMemberId()))
                .filter(row -> confirmedByMemberId.get(row.getMemberId()).getAmountCents() == row.getAmountCents())
                .toList();
        if (confirmedRows.size() != confirmed.size()) {
            throw new ConflictException(Error.DUES_LIST_CHANGED);
        }
        return confirmedRows;
    }

    private static void validateNotAddedYet(Set<Long> membersWithDues, boolean repeatConfirmed) {
        if (!repeatConfirmed && !membersWithDues.isEmpty()) {
            throw new ConflictException(Error.DUES_ALREADY_ADDED);
        }
    }

    private static DuesSettingsDto toSettingsDto(Organisation organisation) {
        return new DuesSettingsDto(organisation.getDuesCents(), organisation.getClubDuesCents(), organisation.getVersion());
    }

    // Every city has its row from the start (CityService makes it with the city)
    private Organisation getValidOrganisationBy(City city) {
        return organisationRepository.findByCity(city.getId())
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private Organisation getValidOrganisationForUpdateBy(City city) {
        return organisationRepository.findForUpdateByCity(city.getId())
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // JPA checks the version it loaded itself; this compares the version the treasurer's form was loaded with
    private static void validateVersion(Organisation organisation, Long requestVersion) {
        if (!organisation.getVersion().equals(requestVersion)) {
            throw new ObjectOptimisticLockingFailureException(Organisation.class, organisation.getId());
        }
    }
}
