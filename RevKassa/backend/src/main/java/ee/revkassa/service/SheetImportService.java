package ee.revkassa.service;

import ee.revkassa.controller.admin.sheetimport.dto.SheetDifferenceDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetDuplicateDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetImportDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetImportRequestDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetPreviewDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetPreviewMemberDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetProblemDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.ConflictException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.receipt.Receipt;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import ee.revkassa.persistence.receiptsource.ReceiptSource;
import ee.revkassa.persistence.receiptsource.ReceiptSourceRepository;
import ee.revkassa.persistence.sheetimport.SheetImport;
import ee.revkassa.persistence.sheetimport.SheetImportMapper;
import ee.revkassa.persistence.sheetimport.SheetImportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Moves the treasurer's sheet into the app, once (docs/LAEKURI-TABEL.md). The preview saves nothing and shows who would
 * get the rows and where the sheet's own numbers differ from the app's calculation. The import takes the same file again,
 * works everything out anew and saves all of it or nothing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SheetImportService {

    static final int MAX_LISTED_DIFFERENCES = 500;

    private final SheetReader sheetReader;
    private final SheetImportPlanner sheetImportPlanner;
    private final SheetImportWriter sheetImportWriter;
    private final SheetImportRepository sheetImportRepository;
    private final SheetImportMapper sheetImportMapper;
    private final ReceiptSourceRepository receiptSourceRepository;
    private final ClaimRepository claimRepository;
    private final ReceiptRepository receiptRepository;
    private final MemberRepository memberRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public SheetImportDto getImport() {
        return sheetImportRepository.findDone().map(sheetImportMapper::toSheetImportDto).orElseGet(() -> {
            SheetImportDto notDone = new SheetImportDto();
            notDone.setImported(false);
            return notDone;
        });
    }

    @Transactional(readOnly = true)
    public SheetPreviewDto preview(byte[] file) {
        validateNotImported();
        SheetData sheet = sheetReader.read(file);
        SheetImportPlan plan = sheetImportPlanner.plan(sheet, List.of());
        SheetCalculation calculation = calculate(sheet);
        List<SheetDifference> differences = SheetComparison.compare(sheet, calculation);
        SheetPreviewDto preview = new SheetPreviewDto();
        preview.setFileHash(sheet.fileHash());
        preview.setImportable(!plan.isBlocked());
        preview.setClaimCount(sheet.claims().size());
        preview.setReceiptCount(sheet.receipts().size());
        preview.setMembers(toPreviewMembers(sheet, plan, calculation));
        preview.setProblems(plan.problems().stream()
                .map(problem -> new SheetProblemDto(problem.kind(), problem.kind().isBlocking(), problem.page(), problem.row(), problem.name()))
                .toList());
        preview.setDuplicates(findDuplicates(sheet, plan));
        preview.setDifferenceCount(differences.size());
        preview.setUnexpectedDifferenceCount((int) differences.stream().filter(difference -> !difference.expected()).count());
        preview.setDifferences(differences.stream().limit(MAX_LISTED_DIFFERENCES).map(SheetImportService::toSheetDifferenceDto).toList());
        log.info("Treasurer's sheet previewed: members={}, claims={}, receipts={}, differences={}", plan.members().size(), sheet.claims().size(),
                sheet.receipts().size(), differences.size());
        return preview;
    }

    @Transactional
    public SheetImportDto importSheet(byte[] file, SheetImportRequestDto request, Long adminId) {
        SheetData sheet = sheetReader.read(file);
        if (!sheet.fileHash().equals(request.getFileHash())) {
            throw new ConflictException(Error.SHEET_CHANGED);
        }
        // A second import waits here until the first one ends, and is then refused
        sheetImportWriter.lockTables();
        validateNotImported();
        SheetImportPlan plan = sheetImportPlanner.plan(sheet, request.getMembers());
        if (plan.isBlocked()) {
            throw new BadRequestException(Error.SHEET_ROWS_INVALID);
        }
        int differenceCount = SheetComparison.compare(sheet, calculate(sheet)).size();
        sheetImportWriter.write(sheet, plan, adminId);
        SheetImport sheetImport = sheetImportRepository.saveAndFlush(createSheetImport(sheet, plan, differenceCount, adminId));
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.SHEET_IMPORTED).details(new AuditDetails()
                .add("liikmeid", sheetImport.getMemberCount())
                .add("nõudeid", sheetImport.getClaimCount())
                .add("laekumisi", sheetImport.getReceiptCount())
                .add("erinevusi tabelist", differenceCount)));
        log.info("Treasurer's sheet imported: members={}, claims={}, receipts={}, differences={}, adminId={}", sheetImport.getMemberCount(),
                sheetImport.getClaimCount(), sheetImport.getReceiptCount(), differenceCount, adminId);
        return sheetImportMapper.toSheetImportDto(sheetImport);
    }

    private void validateNotImported() {
        if (sheetImportRepository.findDone().isPresent()) {
            throw new ForbiddenException(Error.SHEET_ALREADY_IMPORTED);
        }
    }

    private SheetCalculation calculate(SheetData sheet) {
        Map<String, ReceiptGroupEnum> sourceGroups = receiptSourceRepository.findAllSources().stream()
                .collect(Collectors.toMap(source -> SheetData.keyOf(source.getName()), ReceiptSource::getReportGroup));
        return new SheetCalculation(sheet, sourceGroups);
    }

    private SheetImport createSheetImport(SheetData sheet, SheetImportPlan plan, int differenceCount, Long adminId) {
        SheetImport sheetImport = new SheetImport();
        sheetImport.setFileHash(sheet.fileHash());
        sheetImport.setMemberCount(plan.members().size());
        sheetImport.setClaimCount(sheet.claims().size());
        sheetImport.setReceiptCount(sheet.receipts().size());
        sheetImport.setDifferenceCount(differenceCount);
        sheetImport.setCreatedBy(memberRepository.findById(adminId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND)));
        sheetImport.setCreatedAt(OffsetDateTime.now(clock));
        return sheetImport;
    }

    // ---- preview ----

    private static List<SheetPreviewMemberDto> toPreviewMembers(SheetData sheet, SheetImportPlan plan, SheetCalculation calculation) {
        Map<String, Long> claimCounts = sheet.claims().stream()
                .collect(Collectors.groupingBy(claim -> SheetData.keyOf(claim.name()), Collectors.counting()));
        Map<String, Long> receiptCounts = sheet.receipts().stream()
                .collect(Collectors.groupingBy(receipt -> SheetData.keyOf(receipt.name()), Collectors.counting()));
        return plan.members().stream().map(member -> {
            String key = SheetData.keyOf(member.name());
            SheetPreviewMemberDto dto = new SheetPreviewMemberDto();
            dto.setRegisterName(member.name());
            dto.setInRegister(member.person() != null);
            dto.setMemberId(member.account() == null ? null : member.account().getId());
            dto.setMemberName(member.account() == null ? null : member.account().getDisplayName());
            dto.setEmail(member.email());
            dto.setLevelName(member.level().getName());
            dto.setResigned(member.person() != null && member.person().resigned());
            dto.setDeceased(member.person() != null && !member.person().alive());
            dto.setCityId(member.city().getId());
            dto.setCityName(member.city().getName());
            dto.setCityReason(member.cityReason());
            dto.setClaimCount(claimCounts.getOrDefault(key, 0L).intValue());
            dto.setReceiptCount(receiptCounts.getOrDefault(key, 0L).intValue());
            dto.setOwedCents(calculation.balanceOf(member.name()));
            return dto;
        }).toList();
    }

    private static SheetDifferenceDto toSheetDifferenceDto(SheetDifference difference) {
        return new SheetDifferenceDto(difference.kind(), difference.row(), difference.name(), difference.label(), difference.sheetValue(),
                difference.appValue(), difference.expected());
    }

    private record RowKey(Long memberId, long amountCents, LocalDate date) {
    }

    // Each row of the sheet explains one row of the app at most
    private List<SheetDuplicateDto> findDuplicates(SheetData sheet, SheetImportPlan plan) {
        Map<String, Long> accountIds = new HashMap<>();
        plan.members().stream().filter(member -> member.account() != null)
                .forEach(member -> accountIds.put(SheetData.keyOf(member.name()), member.account().getId()));
        if (accountIds.isEmpty()) {
            return List.of();
        }
        Map<RowKey, List<SheetClaim>> sheetClaims = sheet.claims().stream()
                .collect(Collectors.groupingBy(claim -> new RowKey(accountIds.get(SheetData.keyOf(claim.name())), claim.amountCents(), claim.date()),
                        Collectors.toCollection(ArrayList::new)));
        Map<RowKey, List<SheetReceipt>> sheetReceipts = sheet.receipts().stream()
                .collect(Collectors.groupingBy(receipt -> new RowKey(accountIds.get(SheetData.keyOf(receipt.name())), receipt.amountCents(), receipt.date()),
                        Collectors.toCollection(ArrayList::new)));
        List<SheetDuplicateDto> duplicates = new ArrayList<>();
        for (Claim claim : claimRepository.findOfMembers(accountIds.values())) {
            takeFirst(sheetClaims.get(new RowKey(claim.getMember().getId(), claim.getAmountCents(), claim.getClaimDate())), row -> duplicates.add(
                    new SheetDuplicateDto(claim.getId(), null, row.row(), row.name(), row.amountCents(), row.date(), claim.getDescription())));
        }
        for (Receipt receipt : receiptRepository.findOfMembers(accountIds.values())) {
            takeFirst(sheetReceipts.get(new RowKey(receipt.getMember().getId(), receipt.getAmountCents(), receipt.getReceiptDate())), row ->
                    duplicates.add(new SheetDuplicateDto(null, receipt.getId(), row.row(), row.name(), row.amountCents(), row.date(),
                            receipt.getDescription())));
        }
        return duplicates;
    }

    private static <T> void takeFirst(List<T> rows, Consumer<T> consumer) {
        if (rows != null && !rows.isEmpty()) {
            consumer.accept(rows.removeFirst());
        }
    }
}
