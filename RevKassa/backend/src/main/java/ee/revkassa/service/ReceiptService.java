package ee.revkassa.service;

import ee.revkassa.controller.admin.receipt.dto.ReceiptDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptPageDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptRequestDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptUpdateRequestDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptsCreateRequestDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptsCreateResponseDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.AdminRightsService;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.receipt.Receipt;
import ee.revkassa.persistence.receipt.ReceiptMapper;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.receipt.ReceiptRow;
import ee.revkassa.persistence.receipt.ReceiptSortEnum;
import ee.revkassa.persistence.receipt.ReceiptStatusEnum;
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
import java.util.Objects;

/**
 * The treasurer's receipts, changed by the same rules as claims (ClaimService). A receipt of an unknown payer changes no
 * balance; once the payer is set, its whole amount goes to their balance.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReceiptService {

    public static final int PAGE_SIZE = 50;

    private static final String UNKNOWN_PAYER = "maksja teadmata";
    private static final String CHANGED = "muudetud";
    private static final String DELETED = "kustutatud";

    private final ReceiptRepository receiptRepository;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AccountService accountService;
    private final ReceiptMapper receiptMapper;
    private final ReceiptSourceService receiptSourceService;
    private final AdminRightsService adminRightsService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * What is used of each receipt counts the bar, as the balance does. The filters never change it.
     *
     * @param unknownPayerOnly receipts without a member
     * @param month            of the receipt date
     * @param source           the whole source, any case
     * @param search           part of the member's names, the description, source, transaction type or note, any case
     * @param sort             null = the newest first
     */
    @Transactional(readOnly = true)
    public ReceiptPageDto getReceipts(Long cityId, Long memberId, boolean unknownPayerOnly, YearMonth month, ReceiptStatusEnum status,
                                      String source, String search, ReceiptSortEnum sort, boolean descending, int page) {
        if (cityId != null) {
            cityResolver.getValidCityBy(cityId);
        }
        List<ReceiptRow> rows = receiptRepository.findRows(null, memberId, cityId, true, unknownPayerOnly, status == null ? null : status.name(),
                month == null ? null : month.atDay(1), month == null ? null : month.plusMonths(1).atDay(1), cleanText(source),
                AuditLogService.toLikePattern(search), (sort == null ? ReceiptSortEnum.POSITION : sort).name(), descending || sort == null,
                PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        return new ReceiptPageDto(receiptMapper.toReceiptDtos(rows.stream().limit(PAGE_SIZE).toList()), page, rows.size() > PAGE_SIZE);
    }

    /**
     * All of them or none, in the order given.
     */
    @Transactional
    public ReceiptsCreateResponseDto addReceipts(Long cityId, ReceiptsCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        return new ReceiptsCreateResponseDto(request.getReceipts().stream()
                .map(receipt -> addReceipt(toReceiptData(receipt, city.getId(), null), adminId))
                .toList());
    }

    /**
     * The right in the receipt's present city is already checked; moving it needs the right in the new one too.
     */
    @Transactional
    public ReceiptDto updateReceipt(Long receiptId, ReceiptUpdateRequestDto request, MemberPrincipal principal) {
        adminRightsService.validateMayEdit(principal, AdminPageEnum.RECEIPTS, request.getCityId());
        String presentSource = getValidReceiptBy(receiptId, request.getVersion()).getSource();
        updateReceipt(receiptId, request.getVersion(), toReceiptData(request, request.getCityId(), presentSource), principal.memberId());
        receiptRepository.flush();
        List<ReceiptRow> rows = receiptRepository.findRows(receiptId, request.getMemberId(), request.getCityId(), true, false, null, null, null,
                null, null, ReceiptSortEnum.POSITION.name(), false, 1, 0);
        return receiptMapper.toReceiptDto(rows.getFirst());
    }

    /**
     * @return the new receipt's id
     */
    @Transactional
    public Long addReceipt(ReceiptData data, Long adminId) {
        Member admin = getValidMemberBy(adminId);
        Receipt receipt = new Receipt();
        fill(receipt, data);
        receipt.setCreatedBy(admin);
        receipt.setCreatedAt(OffsetDateTime.now(clock));
        receiptRepository.save(receipt);
        post(receipt, receipt.getAmountCents(), null, admin);
        recordInAuditLog(AuditActionEnum.RECEIPT_ADDED, receipt, adminId, describe(receipt));
        log.info("Receipt added: receiptId={}, memberId={}, cityId={}, adminId={}", receipt.getId(), data.memberId(), data.cityId(), adminId);
        return receipt.getId();
    }

    /**
     * May also move the receipt to another member or city: then both balances change.
     */
    @Transactional
    public void updateReceipt(Long receiptId, Long version, ReceiptData data, Long adminId) {
        Receipt receipt = getValidReceiptBy(receiptId, version);
        Member admin = getValidMemberBy(adminId);
        long oldAmountCents = receipt.getAmountCents();
        LoggedValues before = LoggedValues.of(receipt);
        if (isOf(receipt, data)) {
            fill(receipt, data);
            post(receipt, data.amountCents() - oldAmountCents, CHANGED, admin);
        } else {
            post(receipt, -oldAmountCents, CHANGED, admin);
            fill(receipt, data);
            post(receipt, data.amountCents(), CHANGED, admin);
        }
        recordInAuditLog(AuditActionEnum.RECEIPT_UPDATED, receipt, adminId, before.describeChangesTo(LoggedValues.of(receipt)));
        log.info("Receipt changed: receiptId={}, memberId={}, cityId={}, adminId={}", receiptId, data.memberId(), data.cityId(), adminId);
    }

    @Transactional
    public void deleteReceipt(Long receiptId, Long version, Long adminId) {
        Receipt receipt = getValidReceiptBy(receiptId, version);
        Member admin = getValidMemberBy(adminId);
        receipt.setDeletedAt(OffsetDateTime.now(clock));
        receipt.setDeletedBy(admin);
        post(receipt, -receipt.getAmountCents(), DELETED, admin);
        recordInAuditLog(AuditActionEnum.RECEIPT_DELETED, receipt, adminId, describe(receipt));
        log.info("Receipt deleted: receiptId={}, adminId={}", receiptId, adminId);
    }

    // What the activity log compares; read before the receipt is changed
    private record LoggedValues(String memberName, String cityName, Long amountCents, String description, LocalDate receiptDate, String source,
                                String transactionType, String note) {

        static LoggedValues of(Receipt receipt) {
            return new LoggedValues(nameOf(receipt.getMember()), receipt.getCity().getName(), receipt.getAmountCents(), receipt.getDescription(),
                    receipt.getReceiptDate(), receipt.getSource(), receipt.getTransactionType(), receipt.getNote());
        }

        AuditDetails describeChangesTo(LoggedValues after) {
            return new AuditDetails()
                    .change("liige", memberName, after.memberName)
                    .change("linn", cityName, after.cityName)
                    .changeEuro("summa", amountCents, after.amountCents)
                    .change("mis", description, after.description)
                    .change("kuupäev", AuditDetails.date(receiptDate), AuditDetails.date(after.receiptDate))
                    .change("allikas", source, after.source)
                    .change("tehinguliik", transactionType, after.transactionType)
                    .change("kommentaar", note, after.note);
        }
    }

    private static String nameOf(Member member) {
        return member == null ? UNKNOWN_PAYER : member.getDisplayName();
    }

    private static String cleanText(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    // presentSource may stay, also when it is switched off or came from somewhere else (an import)
    private ReceiptData toReceiptData(ReceiptRequestDto request, Long cityId, String presentSource) {
        String source = cleanText(request.getSource());
        return new ReceiptData(request.getMemberId(), cityId, request.getAmountCents(), cleanText(request.getDescription()), request.getReceiptDate(),
                source == null || source.equals(presentSource) ? source : receiptSourceService.getValidActiveSourceNameBy(source),
                cleanText(request.getTransactionType()), cleanText(request.getNote()));
    }

    private static AuditDetails describe(Receipt receipt) {
        return new AuditDetails()
                .addEuro("summa", receipt.getAmountCents())
                .add("mis", receipt.getDescription())
                .add("kuupäev", AuditDetails.date(receipt.getReceiptDate()))
                .add("allikas", receipt.getSource())
                .add("tehinguliik", receipt.getTransactionType())
                .add("kommentaar", receipt.getNote());
    }

    // Named by the payer, so the log can be searched by the member's name
    private void recordInAuditLog(AuditActionEnum action, Receipt receipt, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.RECEIPT, receipt.getId(), nameOf(receipt.getMember()))
                .details(details)
                .city(receipt.getCity()));
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private void fill(Receipt receipt, ReceiptData data) {
        City city = cityResolver.getValidCityBy(data.cityId());
        receipt.setMember(data.memberId() == null ? null : getValidMemberBy(data.memberId()));
        receipt.setCity(city);
        receipt.setAmountCents(data.amountCents());
        receipt.setDescription(data.description());
        receipt.setReceiptDate(data.receiptDate());
        receipt.setSource(data.source());
        receipt.setTransactionType(data.transactionType());
        receipt.setNote(data.note());
    }

    // The amount is the balance's change: positive = the member owes less
    private void post(Receipt receipt, long amountCents, String note, Member admin) {
        if (receipt.getMember() != null && amountCents != 0) {
            accountService.post(AccountPosting.receipt(receipt, amountCents, note, admin));
        }
    }

    // JPA checks the version it loaded itself; this compares the version the treasurer's form was loaded with
    private Receipt getValidReceiptBy(Long receiptId, Long version) {
        Receipt receipt = receiptRepository.findNotDeleted(receiptId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (!receipt.getVersion().equals(version)) {
            throw new ObjectOptimisticLockingFailureException(Receipt.class, receiptId);
        }
        return receipt;
    }

    private static boolean isOf(Receipt receipt, ReceiptData data) {
        Long memberId = receipt.getMember() == null ? null : receipt.getMember().getId();
        return Objects.equals(memberId, data.memberId()) && receipt.getCity().getId().equals(data.cityId());
    }
}
