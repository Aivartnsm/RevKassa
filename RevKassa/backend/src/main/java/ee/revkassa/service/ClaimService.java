package ee.revkassa.service;

import ee.revkassa.controller.admin.claim.dto.ClaimDto;
import ee.revkassa.controller.admin.claim.dto.ClaimPageDto;
import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import ee.revkassa.controller.admin.claim.dto.ClaimUpdateRequestDto;
import ee.revkassa.controller.admin.claim.dto.ClaimsCreateRequestDto;
import ee.revkassa.controller.admin.claim.dto.ClaimsCreateResponseDto;
import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.AdminRightsService;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimMapper;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimRow;
import ee.revkassa.persistence.claim.ClaimSortEnum;
import ee.revkassa.persistence.claim.ClaimStatusEnum;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.claim.ClaimViewEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.role.AdminPageEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * The treasurer's claims. Every change posts the difference to the ledger in the same transaction, so the balance
 * follows; a change of 0 € posts nothing. A new claim goes last in the order, also with an earlier date, and changing a
 * claim keeps its place. Deleting keeps the row, but it counts nowhere any more.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClaimService {

    public static final int PAGE_SIZE = 50;

    private static final String CHANGED = "muudetud";
    private static final String DELETED = "kustutatud";

    private final ClaimRepository claimRepository;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AccountService accountService;
    private final RevkassaProperties properties;
    private final ClaimMapper claimMapper;
    private final AdminRightsService adminRightsService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * What is left of each claim counts the bar, as the balance does. The filters never change it.
     *
     * @param month  of the claim date
     * @param source the whole source, any case
     * @param search part of the member's names, the description, source, transaction type or note, any case
     * @param sort   null = the newest first; the settled view by description and then the day it was settled
     */
    @Transactional(readOnly = true)
    public ClaimPageDto getClaims(ClaimViewEnum view, Long cityId, Long memberId, YearMonth month, ClaimStatusEnum status, String source,
                                  String search, ClaimSortEnum sort, boolean descending, int page) {
        if (cityId != null) {
            cityResolver.getValidCityBy(cityId);
        }
        if (view == ClaimViewEnum.SETTLED && status != null && status != ClaimStatusEnum.SETTLED) {
            return new ClaimPageDto(List.of(), page, false);
        }
        ClaimStatusEnum shownStatus = view == ClaimViewEnum.SETTLED ? ClaimStatusEnum.SETTLED : status;
        ClaimSortEnum shownSort = sort != null ? sort : defaultSort(view);
        boolean newestFirst = sort == null && shownSort == ClaimSortEnum.POSITION;
        List<ClaimRow> rows = claimRepository.findRows(null, memberId, cityId, true, view == ClaimViewEnum.OPEN,
                shownStatus == null ? null : shownStatus.name(), month == null ? null : month.atDay(1),
                month == null ? null : month.plusMonths(1).atDay(1), cleanText(source), AuditLogService.toLikePattern(search),
                shownSort.name(), descending || newestFirst, PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        return new ClaimPageDto(claimMapper.toClaimDtos(rows.stream().limit(PAGE_SIZE).toList()), page, rows.size() > PAGE_SIZE);
    }

    /**
     * All of them or none, in the order given. Two or more share a batch id.
     */
    @Transactional
    public ClaimsCreateResponseDto addClaims(Long cityId, ClaimsCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        UUID batchId = request.getClaims().size() > 1 ? UUID.randomUUID() : null;
        return new ClaimsCreateResponseDto(request.getClaims().stream()
                .map(claim -> addClaim(toClaimData(claim, city.getId()), ClaimTypeEnum.MANUAL, batchId, adminId))
                .toList());
    }

    /**
     * The right in the claim's present city is already checked; moving it needs the right in the new one too.
     */
    @Transactional
    public ClaimDto updateClaim(Long claimId, ClaimUpdateRequestDto request, MemberPrincipal principal) {
        adminRightsService.validateMayEdit(principal, AdminPageEnum.CLAIMS, request.getCityId());
        updateClaim(claimId, request.getVersion(), toClaimData(request, request.getCityId()), principal.memberId());
        claimRepository.flush();
        List<ClaimRow> rows = claimRepository.findRows(claimId, request.getMemberId(), request.getCityId(), true, false, null, null, null,
                null, null, ClaimSortEnum.POSITION.name(), false, 1, 0);
        return claimMapper.toClaimDto(rows.getFirst());
    }

    /**
     * @param batchId the same for claims added together, otherwise null
     * @return the new claim's id
     */
    @Transactional
    public Long addClaim(ClaimData data, ClaimTypeEnum type, UUID batchId, Long adminId) {
        Member admin = getValidMemberBy(adminId);
        Claim claim = new Claim();
        fill(claim, data);
        claim.setType(type);
        claim.setBatchId(batchId);
        claim.setCreatedBy(admin);
        claim.setCreatedAt(OffsetDateTime.now(clock));
        claimRepository.save(claim);
        post(claim, -claim.getAmountCents(), null, admin);
        recordInAuditLog(AuditActionEnum.CLAIM_ADDED, claim, adminId, describe(claim));
        log.info("Claim added: claimId={}, memberId={}, cityId={}, type={}, adminId={}", claim.getId(), data.memberId(),
                data.cityId(), type, adminId);
        return claim.getId();
    }

    /**
     * May also move the claim to another member or city: then both balances change.
     */
    @Transactional
    public void updateClaim(Long claimId, Long version, ClaimData data, Long adminId) {
        Claim claim = getValidClaimBy(claimId, version);
        Member admin = getValidMemberBy(adminId);
        long oldAmountCents = claim.getAmountCents();
        LoggedValues before = LoggedValues.of(claim);
        if (isOf(claim, data)) {
            fill(claim, data);
            post(claim, oldAmountCents - data.amountCents(), CHANGED, admin);
        } else {
            post(claim, oldAmountCents, CHANGED, admin);
            fill(claim, data);
            post(claim, -data.amountCents(), CHANGED, admin);
        }
        recordInAuditLog(AuditActionEnum.CLAIM_UPDATED, claim, adminId, before.describeChangesTo(LoggedValues.of(claim)));
        log.info("Claim changed: claimId={}, memberId={}, cityId={}, adminId={}", claimId, data.memberId(), data.cityId(), adminId);
    }

    /**
     * For claims another part of the app made (an event fee): only the amount changes.
     *
     * @param ledgerNote shown to the member in their history; null = only that the claim was changed
     */
    @Transactional
    public void changeAmount(Claim claim, long amountCents, String ledgerNote, Long adminId) {
        long oldAmountCents = claim.getAmountCents();
        if (amountCents == oldAmountCents) {
            return;
        }
        claim.setAmountCents(amountCents);
        post(claim, oldAmountCents - amountCents, ledgerNote != null ? ledgerNote : CHANGED, getValidMemberBy(adminId));
        recordInAuditLog(AuditActionEnum.CLAIM_UPDATED, claim, adminId, new AuditDetails()
                .changeEuro("summa", oldAmountCents, amountCents)
                .add("märkus", ledgerNote));
        log.info("Claim amount changed: claimId={}, memberId={}, adminId={}", claim.getId(), claim.getMember().getId(), adminId);
    }

    @Transactional
    public void deleteClaim(Long claimId, Long version, Long adminId) {
        Claim claim = getValidClaimBy(claimId, version);
        Member admin = getValidMemberBy(adminId);
        claim.setDeletedAt(OffsetDateTime.now(clock));
        claim.setDeletedBy(admin);
        post(claim, claim.getAmountCents(), DELETED, admin);
        recordInAuditLog(AuditActionEnum.CLAIM_DELETED, claim, adminId, describe(claim));
        log.info("Claim deleted: claimId={}, memberId={}, adminId={}", claimId, claim.getMember().getId(), adminId);
    }

    // What the activity log compares; read before the claim is changed
    private record LoggedValues(String memberName, String cityName, Long amountCents, String description, LocalDate claimDate, LocalDate dueDate,
                                String source, String transactionType, String note) {

        static LoggedValues of(Claim claim) {
            return new LoggedValues(claim.getMember().getDisplayName(), claim.getCity().getName(), claim.getAmountCents(), claim.getDescription(),
                    claim.getClaimDate(), claim.getDueDate(), claim.getSource(), claim.getTransactionType(), claim.getNote());
        }

        AuditDetails describeChangesTo(LoggedValues after) {
            return new AuditDetails()
                    .change("liige", memberName, after.memberName)
                    .change("linn", cityName, after.cityName)
                    .changeEuro("summa", amountCents, after.amountCents)
                    .change("mis", description, after.description)
                    .change("kuupäev", AuditDetails.date(claimDate), AuditDetails.date(after.claimDate))
                    .change("tähtaeg", AuditDetails.date(dueDate), AuditDetails.date(after.dueDate))
                    .change("allikas", source, after.source)
                    .change("tehinguliik", transactionType, after.transactionType)
                    .change("kommentaar", note, after.note);
        }
    }

    private static ClaimSortEnum defaultSort(ClaimViewEnum view) {
        return view == ClaimViewEnum.SETTLED ? ClaimSortEnum.DESCRIPTION : ClaimSortEnum.POSITION;
    }

    private static String cleanText(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static ClaimData toClaimData(ClaimRequestDto request, Long cityId) {
        return new ClaimData(request.getMemberId(), cityId, request.getAmountCents(), request.getDescription().strip(), request.getClaimDate(),
                request.getDueDate(), cleanText(request.getSource()), cleanText(request.getTransactionType()), cleanText(request.getNote()));
    }

    private static AuditDetails describe(Claim claim) {
        return new AuditDetails()
                .addEuro("summa", claim.getAmountCents())
                .add("mis", claim.getDescription())
                .add("kuupäev", AuditDetails.date(claim.getClaimDate()))
                .add("tähtaeg", AuditDetails.date(claim.getDueDate()))
                .add("allikas", claim.getSource())
                .add("tehinguliik", claim.getTransactionType())
                .add("kommentaar", claim.getNote());
    }

    // Named by the member, so the log can be searched by it
    private void recordInAuditLog(AuditActionEnum action, Claim claim, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.CLAIM, claim.getId(), claim.getMember().getDisplayName())
                .details(details)
                .city(claim.getCity()));
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private void fill(Claim claim, ClaimData data) {
        City city = cityResolver.getValidCityBy(data.cityId());
        claim.setMember(getValidMemberBy(data.memberId()));
        claim.setCity(city);
        claim.setAmountCents(data.amountCents());
        claim.setDescription(data.description());
        claim.setClaimDate(data.claimDate());
        claim.setDueDate(data.dueDate() != null ? data.dueDate() : data.claimDate().plusDays(properties.claim().dueDays()));
        claim.setSource(data.source());
        claim.setTransactionType(data.transactionType());
        claim.setNote(data.note());
    }

    // The amount is the balance's change: negative = the member owes more
    private void post(Claim claim, long amountCents, String note, Member admin) {
        if (amountCents != 0) {
            accountService.post(AccountPosting.claim(claim, amountCents, note, admin));
        }
    }

    // JPA checks the version it loaded itself; this compares the version the treasurer's form was loaded with
    private Claim getValidClaimBy(Long claimId, Long version) {
        Claim claim = claimRepository.findNotDeleted(claimId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (!claim.getVersion().equals(version)) {
            throw new ObjectOptimisticLockingFailureException(Claim.class, claimId);
        }
        return claim;
    }

    private static boolean isOf(Claim claim, ClaimData data) {
        return claim.getMember().getId().equals(data.memberId()) && claim.getCity().getId().equals(data.cityId());
    }
}
