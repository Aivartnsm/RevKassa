package ee.revkassa.service;

import ee.revkassa.controller.admin.sheetimport.dto.BarMonthDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckRowDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckRowValuesDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckSummaryDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetImportDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetProblemDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetTakeOverRequestDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetTakeOverRowDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.ConflictException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.sheetimport.LedgerRow;
import ee.revkassa.persistence.sheetimport.SheetCheck;
import ee.revkassa.persistence.sheetimport.SheetCheckMapper;
import ee.revkassa.persistence.sheetimport.SheetCheckRepository;
import ee.revkassa.persistence.sheetimport.SheetImport;
import ee.revkassa.persistence.sheetimport.SheetImportMapper;
import ee.revkassa.persistence.sheetimport.SheetImportRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The treasurer uses the sheet beside the app for a while. Each comparison reads a newer file, shows what differs and
 * keeps only the numbers of differences. The sheet is right: the admin chooses which rows the app makes like it. Nothing
 * is ever written to the sheet.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SheetCheckService {

    static final int MAX_LISTED = 500;
    private static final int LISTED_CHECKS = 50;

    private final SheetReader sheetReader;
    private final SheetChecker sheetChecker;
    private final SheetImportWriter sheetImportWriter;
    private final SheetImportRepository sheetImportRepository;
    private final SheetImportMapper sheetImportMapper;
    private final SheetCheckRepository sheetCheckRepository;
    private final SheetCheckMapper sheetCheckMapper;
    private final MemberRepository memberRepository;
    private final CityRepository cityRepository;
    private final CityResolver cityResolver;
    private final ClaimService claimService;
    private final ReceiptService receiptService;
    private final AuditLogService auditLogService;
    private final EntityManager entityManager;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<SheetCheckSummaryDto> getChecks() {
        return sheetCheckMapper.toSheetCheckSummaryDtos(sheetCheckRepository.findNewest(Limit.of(LISTED_CHECKS)));
    }

    // For copying into the sheet as claims "Baar kk-aaaa"
    @Transactional(readOnly = true)
    public List<BarMonthDto> getBarMonths(YearMonth month) {
        return sheetCheckMapper.toBarMonthDtos(sheetCheckRepository.findBarMonths(month.toString()));
    }

    @Transactional
    public SheetCheckDto check(byte[] file, Long adminId) {
        getValidParallelImport();
        return saveCheck(sheetReader.read(file), adminId);
    }

    /**
     * All of the chosen rows or none. The rows that both have get the sheet's order, also when nothing is chosen.
     *
     * @return the same file compared again
     */
    @Transactional
    public SheetCheckDto takeOver(byte[] file, SheetTakeOverRequestDto request, Long adminId) {
        SheetData sheet = sheetReader.read(file);
        if (!sheet.fileHash().equals(request.getFileHash())) {
            throw new ConflictException(Error.SHEET_CHANGED);
        }
        // So that no row changes between comparing and writing
        sheetImportWriter.lockTables();
        getValidParallelImport();
        SheetCheckResult result = sheetChecker.check(sheet);
        if (!result.unreadable().isEmpty()) {
            throw new BadRequestException(Error.SHEET_ROWS_INVALID);
        }
        takeRows(request.getRows(), result, adminId);
        entityManager.flush();
        int reorderedCount = putInSheetOrder(sheet);
        // The new positions are not in the entities loaded before
        entityManager.clear();
        recordTakeOver(request.getRows(), reorderedCount, adminId);
        return saveCheck(sheet, adminId);
    }

    /**
     * Cannot be undone: from now on only the app counts.
     */
    @Transactional
    public SheetImportDto endParallelUse(Long adminId) {
        SheetImport sheetImport = getValidParallelImport();
        sheetImport.setParallelEndedAt(OffsetDateTime.now(clock));
        sheetImport.setParallelEndedBy(getValidMemberBy(adminId));
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.SHEET_PARALLEL_USE_ENDED));
        log.info("Parallel use of the treasurer's sheet ended: adminId={}", adminId);
        return sheetImportMapper.toSheetImportDto(sheetImport);
    }

    private SheetImport getValidParallelImport() {
        SheetImport sheetImport = sheetImportRepository.findDone().orElseThrow(() -> new ForbiddenException(Error.SHEET_NOT_IMPORTED));
        if (sheetImport.getParallelEndedAt() != null) {
            throw new ForbiddenException(Error.SHEET_PARALLEL_USE_ENDED);
        }
        return sheetImport;
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // ---- taking rows over ----

    // How a difference is named in a request
    private record RowKey(SheetRowKindEnum kind, Integer row, Long id) {

        static RowKey of(SheetRowMatch match) {
            return new RowKey(match.kind(), match.sheet() == null ? null : match.sheet().row(), match.app() == null ? null : match.app().id());
        }
    }

    private void takeRows(List<SheetTakeOverRowDto> rows, SheetCheckResult result, Long adminId) {
        Map<RowKey, SheetRowMatch> differences = result.matches().stream().filter(match -> !match.same())
                .collect(Collectors.toMap(RowKey::of, Function.identity()));
        Set<RowKey> taken = new HashSet<>();
        for (SheetTakeOverRowDto row : rows) {
            RowKey key = new RowKey(row.getKind(), row.getRow(), row.getId());
            if (!taken.add(key)) {
                throw new BadRequestException(Error.INVALID_REQUEST);
            }
            SheetRowMatch match = differences.get(key);
            if (match == null || (match.app() != null && !match.app().version().equals(row.getVersion()))) {
                throw new ConflictException(Error.SHEET_CHECK_OUTDATED);
            }
            takeRow(match, row.getCityId(), result, adminId);
        }
    }

    private void takeRow(SheetRowMatch match, Long chosenCityId, SheetCheckResult result, Long adminId) {
        LedgerRow app = match.app();
        boolean isClaim = match.kind() == SheetRowKindEnum.CLAIM;
        if (match.isOnlyInApp()) {
            if (isClaim) {
                claimService.deleteClaim(app.id(), app.version(), adminId);
            } else {
                receiptService.deleteReceipt(app.id(), app.version(), adminId);
            }
            return;
        }
        SheetRow sheet = match.sheet();
        // The app has no such member
        if (!sheet.isMemberKnown()) {
            throw new BadRequestException(Error.INVALID_REQUEST);
        }
        if (match.isOnlyInSheet()) {
            Long cityId = cityResolver.getValidActiveCityBy(chosenCityId == null ? result.cityIdFor(sheet) : chosenCityId).getId();
            if (isClaim) {
                claimService.addClaim(toClaimData(sheet, null, cityId), ClaimTypeEnum.IMPORT, null, adminId);
            } else {
                receiptService.addReceipt(toReceiptData(sheet, null, cityId), adminId);
            }
        } else if (isClaim) {
            claimService.updateClaim(app.id(), app.version(), toClaimData(sheet, app, app.cityId()), adminId);
        } else {
            receiptService.updateReceipt(app.id(), app.version(), toReceiptData(sheet, app, findCityIdAfter(match, result)), adminId);
        }
    }

    // A receipt whose payer is found out goes to that member's city; otherwise the city stays
    private static Long findCityIdAfter(SheetRowMatch match, SheetCheckResult result) {
        boolean isPayerFound = match.app().memberId() == null && match.sheet().memberId() != null;
        return isPayerFound ? result.cityIdFor(match.sheet()) : match.app().cityId();
    }

    private static ClaimData toClaimData(SheetRow sheet, LedgerRow app, Long cityId) {
        boolean isDayKept = app != null && app.date().equals(sheet.date());
        return new ClaimData(sheet.memberId(), cityId, sheet.amountCents(), sheet.description(), sheet.date(), isDayKept ? app.dueDate() : null,
                keep(sheet.source(), app == null ? null : app.source()),
                keep(sheet.transactionType(), app == null ? null : app.transactionType()),
                keep(sheet.note(), app == null ? null : app.note()));
    }

    private static ReceiptData toReceiptData(SheetRow sheet, LedgerRow app, Long cityId) {
        return new ReceiptData(sheet.memberId(), cityId, sheet.amountCents(), sheet.description(), sheet.date(), sheet.source(),
                keep(sheet.transactionType(), app == null ? null : app.transactionType()),
                keep(sheet.note(), app == null ? null : app.note()));
    }

    // What is not compared is not erased either: an empty cell leaves the app's text
    private static String keep(String sheetText, String appText) {
        return sheetText == null ? appText : sheetText;
    }

    private int putInSheetOrder(SheetData sheet) {
        SheetCheckResult result = sheetChecker.check(sheet);
        for (SheetRowKindEnum kind : SheetRowKindEnum.values()) {
            sheetImportWriter.reorder(kind, SheetChecker.byMember(result.matches().stream().filter(match -> match.kind() == kind).toList()).values());
        }
        return result.reordered().size();
    }

    private void recordTakeOver(List<SheetTakeOverRowDto> rows, int reorderedCount, Long adminId) {
        long added = rows.stream().filter(row -> row.getId() == null).count();
        long deleted = rows.stream().filter(row -> row.getRow() == null).count();
        long changed = rows.size() - added - deleted;
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.SHEET_ROWS_TAKEN).details(new AuditDetails()
                .add("lisatud", added)
                .add("muudetud", changed)
                .add("kustutatud", deleted)
                .add("liikmeid uues järjekorras", reorderedCount)));
        log.info("Rows taken over from the treasurer's sheet: added={}, changed={}, deleted={}, reorderedMembers={}, adminId={}", added, changed,
                deleted, reorderedCount, adminId);
    }

    // ---- comparing ----

    private SheetCheckDto saveCheck(SheetData sheet, Long adminId) {
        SheetCheckResult result = sheetChecker.check(sheet);
        SheetCheck sheetCheck = new SheetCheck();
        sheetCheck.setFileHash(sheet.fileHash());
        sheetCheck.setOnlyInSheetCount(result.onlyInSheet().size());
        sheetCheck.setOnlyInAppCount(result.onlyInApp().size());
        sheetCheck.setChangedCount(result.changed().size());
        sheetCheck.setOrderCount(result.reordered().size());
        sheetCheck.setBalanceCount(result.balances().size());
        sheetCheck.setMonthCount(result.months().size());
        sheetCheck.setBarCount(result.barMonths().size());
        sheetCheck.setCreatedBy(getValidMemberBy(adminId));
        sheetCheck.setCreatedAt(OffsetDateTime.now(clock));
        sheetCheckRepository.save(sheetCheck);
        log.info("Compared with the treasurer's sheet: differences={}, adminId={}", sheetCheck.getDifferenceCount(), adminId);
        return toSheetCheckDto(sheet, result, sheetCheck);
    }

    private SheetCheckDto toSheetCheckDto(SheetData sheet, SheetCheckResult result, SheetCheck sheetCheck) {
        Map<Long, String> cityNames = cityRepository.findAll().stream().collect(Collectors.toMap(City::getId, City::getName));
        Function<List<SheetRowMatch>, List<SheetCheckRowDto>> toRows = matches -> matches.stream().limit(MAX_LISTED)
                .map(match -> toRowDto(match, result, cityNames)).toList();
        SheetCheckDto dto = new SheetCheckDto();
        dto.setFileHash(sheet.fileHash());
        dto.setSummary(sheetCheckMapper.toSheetCheckSummaryDto(sheetCheck));
        dto.setCanTakeOver(result.unreadable().isEmpty());
        dto.setProblems(result.unreadable().stream().limit(MAX_LISTED)
                .map(problem -> new SheetProblemDto(problem.kind(), true, problem.page(), problem.row(), problem.name())).toList());
        dto.setOnlyInSheet(toRows.apply(result.onlyInSheet()));
        dto.setOnlyInApp(toRows.apply(result.onlyInApp()));
        dto.setChanged(toRows.apply(result.changed()));
        dto.setReorderedMembers(result.reordered().stream().limit(MAX_LISTED).map(result.names()::get).toList());
        dto.setBalances(result.balances().stream().limit(MAX_LISTED).toList());
        dto.setMonths(result.months());
        dto.setBarMonths(result.barMonths().stream().limit(MAX_LISTED).toList());
        return dto;
    }

    private static SheetCheckRowDto toRowDto(SheetRowMatch match, SheetCheckResult result, Map<Long, String> cityNames) {
        SheetRow sheet = match.sheet();
        LedgerRow app = match.app();
        SheetCheckRowDto dto = new SheetCheckRowDto();
        dto.setKind(match.kind());
        dto.setMemberKnown(sheet == null || sheet.isMemberKnown());
        if (sheet != null) {
            dto.setRow(sheet.row());
            dto.setSheet(new SheetCheckRowValuesDto(sheet.name(), sheet.amountCents(), sheet.description(), sheet.date(), sheet.source(),
                    sheet.transactionType(), sheet.note()));
        }
        if (app != null) {
            dto.setId(app.id());
            dto.setVersion(app.version());
            dto.setApp(new SheetCheckRowValuesDto(app.memberId() == null ? null : result.names().get(app.memberId()), app.amountCents(),
                    app.description(), app.date(), app.source(), app.transactionType(), app.note()));
        }
        dto.setCityId(findCityId(match, result));
        dto.setCityName(cityNames.get(dto.getCityId()));
        return dto;
    }

    // null = the app has no such member
    private static Long findCityId(SheetRowMatch match, SheetCheckResult result) {
        if (match.isOnlyInSheet()) {
            return result.cityIdFor(match.sheet());
        }
        return match.isOnlyInApp() ? match.app().cityId() : findCityIdAfter(match, result);
    }
}
