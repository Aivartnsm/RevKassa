package ee.revkassa.service;

import ee.revkassa.controller.admin.repart.dto.RepartCreateRequestDto;
import ee.revkassa.controller.admin.repart.dto.RepartCreateResponseDto;
import ee.revkassa.controller.admin.repart.dto.RepartDeleteResponseDto;
import ee.revkassa.controller.admin.repart.dto.RepartPreviewDto;
import ee.revkassa.controller.admin.repart.dto.RepartRowDto;
import ee.revkassa.controller.admin.repart.dto.RepartRowRequestDto;
import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ConflictException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.AdminRightsService;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import ee.revkassa.persistence.role.AdminPageEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * A repart: a shared cost divided between the members living in one city (docs/LAEKURI-TABEL.md 8). The treasurer changes
 * the list as needed and adds it as claims; until then nothing is saved.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepartService {

    private static final String CLUB_SUFFIX = " (30 klubi)";
    private static final DateTimeFormatter SOURCE_FORMAT = DateTimeFormatter.ofPattern("'Lisatud 'dd.MM");

    private final MemberRepository memberRepository;
    private final ClaimRepository claimRepository;
    private final OrganisationRepository organisationRepository;
    private final ClaimService claimService;
    private final CityResolver cityResolver;
    private final AdminRightsService adminRightsService;
    private final RevkassaProperties properties;
    private final Clock clock;

    /**
     * @param amountCents a whole share
     * @param date        the claims' date, null = today; exemptions are looked at on that day
     */
    @Transactional(readOnly = true)
    public RepartPreviewDto getPreview(Long cityId, long amountCents, String description, LocalDate date) {
        City city = cityResolver.getAdminCity(cityId);
        LocalDate claimDate = date != null ? date : LocalDate.now(clock);
        List<RepartRowDto> rows = memberRepository.findRepartPayers(city.getId(), claimDate).stream()
                .map(member -> createRow(member, amountCents, description.strip()))
                .toList();
        return new RepartPreviewDto(UUID.randomUUID(), claimDate, claimDate.plusDays(properties.claim().dueDays()),
                memberRepository.countRepartPayersWithoutResidence(city.getId(), claimDate), rows);
    }

    /**
     * The city's organisation row is locked, so a second click waits, finds the first one's claims and is refused.
     */
    @Transactional
    public RepartCreateResponseDto addRepart(Long cityId, RepartCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        organisationRepository.findForUpdateByCity(city.getId())
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        validateNotAddedYet(request.getBatchId());
        String source = SOURCE_FORMAT.format(LocalDate.now(clock));
        request.getRows().forEach(row -> claimService.addClaim(new ClaimData(row.getMemberId(), city.getId(), row.getAmountCents(),
                row.getDescription().strip(), request.getDate(), null, source, null, null), ClaimTypeEnum.REPART, request.getBatchId(), adminId));
        long totalCents = request.getRows().stream().mapToLong(RepartRowRequestDto::getAmountCents).sum();
        log.info("Repart added: cityId={}, batchId={}, count={}, adminId={}", city.getId(), request.getBatchId(), request.getRows().size(), adminId);
        return new RepartCreateResponseDto(request.getBatchId(), request.getRows().size(), totalCents, source);
    }

    /**
     * Claims deleted one by one before stay as they are.
     */
    @Transactional
    public RepartDeleteResponseDto deleteRepart(UUID batchId, MemberPrincipal principal) {
        List<Claim> claims = claimRepository.findOfBatch(batchId, ClaimTypeEnum.REPART);
        if (claims.isEmpty()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
        claims.stream().map(claim -> claim.getCity().getId()).distinct()
                .forEach(cityId -> adminRightsService.validateMayEdit(principal, AdminPageEnum.CLAIMS, cityId));
        long totalCents = claims.stream().mapToLong(Claim::getAmountCents).sum();
        claims.forEach(claim -> claimService.deleteClaim(claim.getId(), claim.getVersion(), principal.memberId()));
        log.info("Repart taken back: batchId={}, count={}, adminId={}", batchId, claims.size(), principal.memberId());
        return new RepartDeleteResponseDto(claims.size(), totalCents);
    }

    private static RepartRowDto createRow(Member member, long amountCents, String description) {
        int sharePercent = member.getFlatFeeClub() ? 0 : member.getLevel().getRepartPercent();
        RepartRowDto row = new RepartRowDto();
        row.setMemberId(member.getId());
        row.setMemberName(member.getDisplayName());
        row.setRegisterName(member.getRegisterName());
        row.setLevelName(member.getLevel().getName());
        row.setActive(member.getActive());
        row.setSharePercent(sharePercent);
        row.setAmountCents(shareOf(amountCents, sharePercent));
        row.setDescription(member.getFlatFeeClub() ? description + CLUB_SUFFIX : description);
        return row;
    }

    // Half a cent is rounded up
    private static long shareOf(long amountCents, int percent) {
        return (amountCents * percent + 50) / 100;
    }

    private void validateNotAddedYet(UUID batchId) {
        if (claimRepository.existsInBatch(batchId)) {
            throw new ConflictException(Error.REPART_ALREADY_ADDED);
        }
    }
}
