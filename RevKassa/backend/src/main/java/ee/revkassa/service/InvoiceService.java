package ee.revkassa.service;

import ee.revkassa.controller.admin.invoice.dto.InvoiceCandidateDto;
import ee.revkassa.controller.admin.invoice.dto.InvoiceCreateRequestDto;
import ee.revkassa.controller.admin.invoice.dto.InvoiceDto;
import ee.revkassa.controller.admin.invoice.dto.InvoicePageDto;
import ee.revkassa.controller.admin.invoice.dto.InvoicePreviewDto;
import ee.revkassa.controller.admin.invoice.dto.InvoiceSendResultDto;
import ee.revkassa.controller.admin.invoice.dto.InvoiceSendStatusEnum;
import ee.revkassa.controller.admin.invoice.dto.InvoiceSkipReasonEnum;
import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.DataNotFoundException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.mail.MailMessage;
import ee.revkassa.infrastructure.mail.MailSendFailedException;
import ee.revkassa.infrastructure.mail.MailTemplates;
import ee.revkassa.infrastructure.mail.Mailer;
import ee.revkassa.persistence.invoice.Invoice;
import ee.revkassa.persistence.invoice.InvoiceMapper;
import ee.revkassa.persistence.invoice.InvoiceRepository;
import ee.revkassa.persistence.invoice.InvoiceStatusEnum;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimStatusEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.memberbalance.Debtor;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Invoice emails (B26): a payment request for a member's debt in one city, to that city's IBAN. An invoice never changes a balance; the member reports
 * the payment in the app as usual. Each member is invoiced in a transaction of its own, so one bad address does not
 * stop the others. Numbers run per city and year ("2026-0001") under a lock on the city's organisation row, and a FAILED
 * invoice keeps its city and number when it is resent. The lines are what is left of the
 * member's claims and bar purchases in the city. Logs carry ids and numbers only, never addresses or amounts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {

    public static final int PAGE_SIZE = 20;

    static final Duration RECENTLY_INVOICED = Duration.ofDays(7);
    private static final String NUMBER_FORMAT = "%d-%04d";
    private static final String BAR = "Baar · ";
    private static final String PARTLY_SETTLED = " · osaliselt tasutud";
    private static final String CREDIT = "Miinusega nõuded";
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("et"));

    private final InvoiceRepository invoiceRepository;
    private final InvoiceMapper invoiceMapper;
    private final MemberRepository memberRepository;
    private final MemberBalanceRepository memberBalanceRepository;
    private final OrganisationRepository organisationRepository;
    private final CityResolver cityResolver;
    private final ClaimRepository claimRepository;
    private final Mailer mailer;
    private final MailTemplates mailTemplates;
    private final RevkassaProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final AuditLogService auditLogService;
    private final Clock clock;

    /**
     * Every member in debt to the city, also deactivated ones, largest debt first.
     */
    @Transactional(readOnly = true)
    public List<InvoiceCandidateDto> getCandidates(Long cityId) {
        City city = cityResolver.getAdminCity(cityId);
        List<Debtor> debtors = memberBalanceRepository.findDebtors(city.getId(), Pageable.unpaged());
        if (debtors.isEmpty()) {
            return List.of();
        }
        List<Long> memberIds = debtors.stream().map(debtor -> debtor.member().getId()).toList();
        Map<Long, Invoice> latestInvoices = invoiceRepository.findLatestOfMembers(city.getId(), memberIds).stream()
                .collect(Collectors.toMap(invoice -> invoice.getMember().getId(), Function.identity()));
        Set<Long> recentlyInvoiced = new HashSet<>(
                invoiceRepository.findMemberIdsSentSince(city.getId(), memberIds, now().minus(RECENTLY_INVOICED)));
        return debtors.stream()
                .map(debtor -> toCandidateDto(debtor, latestInvoices.get(debtor.member().getId()), recentlyInvoiced))
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoicePreviewDto getPreview(Long cityId, Long memberId) {
        City city = cityResolver.getAdminCity(cityId);
        Organisation organisation = getConfiguredOrganisation(city);
        Member member = getValidMemberBy(memberId);
        long balanceCents = findBalanceIn(city, member);
        if (balanceCents >= 0) {
            throw new ForbiddenException(Error.MEMBER_NOT_IN_DEBT);
        }
        validateHasEmail(member);
        // Not saved: the same email the member would get now, with the next free number
        Invoice invoice = createInvoice(city, member, balanceCents, null);
        MailMessage email = toMailMessage(composeEmail(invoice, organisation));
        return new InvoicePreviewDto(invoice.getNumber(), invoice.getAmountCents(), invoice.getDueDate(),
                email.to(), email.subject(), email.body(), MailTemplates.withCrestEmbedded(email.htmlBody()));
    }

    /**
     * Not one transaction on purpose: every member gets their own, and the result says what happened to each.
     */
    public List<InvoiceSendResultDto> sendInvoices(Long cityId, InvoiceCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        // Checked before anything is sent: without payee and IBAN no invoice can be paid
        getConfiguredOrganisation(city);
        Member admin = getValidMemberBy(adminId);
        List<InvoiceSendResultDto> results = request.getMemberIds().stream()
                .distinct()
                .map(memberId -> invoiceMember(city, memberId, admin))
                .toList();
        log.info("Invoices sent: cityId={}, adminId={}, sent={}, failed={}, skipped={}", city.getId(), adminId,
                countWith(results, InvoiceSendStatusEnum.SENT), countWith(results, InvoiceSendStatusEnum.FAILED),
                countWith(results, InvoiceSendStatusEnum.SKIPPED));
        return results;
    }

    @Transactional(readOnly = true)
    public InvoicePageDto getInvoices(Long cityId, Long memberId, int page) {
        City city = cityResolver.getAdminCity(cityId);
        Slice<Invoice> invoices = invoiceRepository.findInvoices(city.getId(), memberId, PageRequest.of(page, PAGE_SIZE));
        return new InvoicePageDto(invoiceMapper.toInvoiceDtos(invoices.getContent()), page, invoices.hasNext());
    }

    /**
     * Same city, number and due date as the first attempt, to the member's current address (the usual fix is a corrected
     * email). The amount and the lines are what the member owes now: the first email never reached them. Answers with the invoice also when the mail server fails again: then it is still FAILED
     * with the new error.
     */
    @Transactional
    public InvoiceDto resendInvoice(Long invoiceId, Long adminId) {
        Invoice invoice = getValidInvoiceForUpdateBy(invoiceId);
        Organisation organisation = getConfiguredOrganisation(invoice.getCity());
        validateNotSent(invoice);
        long balanceCents = findBalanceIn(invoice.getCity(), invoice.getMember());
        validateStillInDebt(balanceCents);
        validateHasEmail(invoice.getMember());
        invoice.setAmountCents(-balanceCents);
        invoice.setEmailTo(invoice.getMember().getEmail());
        send(invoice, organisation);
        recordInAuditLog(invoice, adminId, true);
        log.info("Invoice resent: invoiceId={}, number={}, status={}, adminId={}", invoice.getId(), invoice.getNumber(),
                invoice.getStatus(), adminId);
        return invoiceMapper.toInvoiceDto(invoice);
    }

    // ---- candidates ----

    private static InvoiceCandidateDto toCandidateDto(Debtor debtor, Invoice latestInvoice, Set<Long> recentlyInvoiced) {
        Member member = debtor.member();
        InvoiceCandidateDto dto = new InvoiceCandidateDto();
        dto.setMemberId(member.getId());
        dto.setDisplayName(member.getDisplayName());
        dto.setEmail(member.getEmail());
        dto.setActive(member.getActive());
        dto.setBalanceCents(debtor.balanceCents());
        if (latestInvoice != null) {
            dto.setLastInvoiceAt(latestInvoice.getCreatedAt());
            dto.setLastInvoiceStatus(latestInvoice.getStatus());
        }
        dto.setDefaultSelected(member.getEmail() != null && !recentlyInvoiced.contains(member.getId()));
        return dto;
    }

    // ---- sending ----

    // An unexpected error rolls back only this member: nothing was saved, so the admin can safely send again
    private InvoiceSendResultDto invoiceMember(City city, Long memberId, Member admin) {
        try {
            return transactionTemplate.execute(status -> createAndSend(city, memberId, admin));
        } catch (RuntimeException e) {
            log.error("Invoice not created: memberId={}", memberId, e);
            return skipped(memberId, InvoiceSkipReasonEnum.ERROR);
        }
    }

    // Runs in the member's own transaction; the organisation row lock is held until it commits
    private InvoiceSendResultDto createAndSend(City city, Long memberId, Member admin) {
        Organisation organisation = getConfiguredOrganisationForUpdate(city);
        Optional<Member> member = memberRepository.findById(memberId);
        if (member.isEmpty()) {
            return skipped(memberId, InvoiceSkipReasonEnum.MEMBER_NOT_FOUND);
        }
        long balanceCents = findBalanceIn(city, member.get());
        if (balanceCents >= 0) {
            return skipped(memberId, InvoiceSkipReasonEnum.NOT_IN_DEBT);
        }
        if (member.get().getEmail() == null) {
            return skipped(memberId, InvoiceSkipReasonEnum.NO_EMAIL);
        }
        Invoice invoice = createInvoice(city, member.get(), balanceCents, admin);
        send(invoice, organisation);
        invoiceRepository.save(invoice);
        recordInAuditLog(invoice, admin.getId(), false);
        log.info("Invoice created: invoiceId={}, cityId={}, number={}, memberId={}, status={}", invoice.getId(),
                city.getId(), invoice.getNumber(), memberId, invoice.getStatus());
        return toSendResult(invoice);
    }

    // A failed email is logged too: the invoice exists and can be sent again
    private void recordInAuditLog(Invoice invoice, Long adminId, boolean resent) {
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.INVOICE_SENT)
                .target(AuditTargetTypeEnum.INVOICE, invoice.getId(), invoice.getMember().getDisplayName())
                .details(new AuditDetails()
                        .add("arve", invoice.getNumber())
                        .addEuro("summa", invoice.getAmountCents())
                        .addText(resent ? "uuesti saadetud" : null)
                        .addText(invoice.getStatus() == InvoiceStatusEnum.FAILED ? "e-kiri ei läinud välja" : null))
                .city(invoice.getCity()));
    }

    private Invoice createInvoice(City city, Member member, long balanceCents, Member admin) {
        OffsetDateTime now = now();
        LocalDate today = now.atZoneSameInstant(ClockConfig.APP_ZONE).toLocalDate();
        Invoice invoice = new Invoice();
        invoice.setCity(city);
        invoice.setNumber(nextNumber(city, today.getYear()));
        invoice.setMember(member);
        invoice.setEmailTo(member.getEmail());
        invoice.setAmountCents(-balanceCents);
        invoice.setDueDate(today.plusDays(properties.invoice().dueDays()));
        invoice.setSentBy(admin);
        invoice.setCreatedAt(now);
        return invoice;
    }

    private String nextNumber(City city, int year) {
        int last = invoiceRepository.findLastNumberOfYear(city.getId(), year + "-%").orElse(0);
        return NUMBER_FORMAT.formatted(year, last + 1);
    }

    private void send(Invoice invoice, Organisation organisation) {
        try {
            mailer.send(toMailMessage(composeEmail(invoice, organisation)));
            invoice.setStatus(InvoiceStatusEnum.SENT);
            invoice.setSentAt(now());
            invoice.setError(null);
        } catch (MailSendFailedException e) {
            invoice.setStatus(InvoiceStatusEnum.FAILED);
            invoice.setError(e.getReason());
            log.warn("Invoice email failed: number={}, memberId={}", invoice.getNumber(), invoice.getMember().getId());
        }
    }

    private InvoiceEmail composeEmail(Invoice invoice, Organisation organisation) {
        return new InvoiceEmail(invoice.getEmailTo(), invoice.getMember().getDisplayName(), invoice.getNumber(),
                invoice.getAmountCents(), invoice.getDueDate(), organisation.getName(), organisation.getIban(),
                createLines(invoice));
    }

    /**
     * What is left of the member's claims in the city, in the order receipts cover them, and of the bar by month. Claims
     * with a negative amount lower the debt but have nothing left themselves, so their part is a line of its own: the
     * lines always add up to the invoice's amount.
     */
    private List<InvoiceLine> createLines(Invoice invoice) {
        Long memberId = invoice.getMember().getId();
        Long cityId = invoice.getCity().getId();
        List<InvoiceLine> lines = new ArrayList<>();
        claimRepository.findOpenClaims(memberId, cityId, true).forEach(claim -> lines.add(new InvoiceLine(
                describe(claim.getDescription(), claim.getStatus()), claim.getDueDate(), claim.getRemainingCents())));
        claimRepository.findOpenBarMonths(memberId, cityId, true).forEach(bar -> lines.add(new InvoiceLine(
                describe(BAR + MONTH_FORMAT.format(YearMonth.parse(bar.getMonth())), bar.getStatus()), null, bar.getRemainingCents())));
        long difference = invoice.getAmountCents() - lines.stream().mapToLong(InvoiceLine::amountCents).sum();
        if (difference != 0) {
            lines.add(new InvoiceLine(CREDIT, null, difference));
        }
        return lines;
    }

    private static String describe(String description, ClaimStatusEnum status) {
        return status == ClaimStatusEnum.PARTLY_SETTLED ? description + PARTLY_SETTLED : description;
    }

    private MailMessage toMailMessage(InvoiceEmail email) {
        return mailTemplates.render(email.to(), email.subject(), "invoice", email.variables());
    }

    private InvoiceSendResultDto toSendResult(Invoice invoice) {
        InvoiceSendResultDto result = new InvoiceSendResultDto();
        result.setMemberId(invoice.getMember().getId());
        result.setStatus(invoice.getStatus() == InvoiceStatusEnum.SENT
                ? InvoiceSendStatusEnum.SENT : InvoiceSendStatusEnum.FAILED);
        result.setInvoice(invoiceMapper.toInvoiceDto(invoice));
        return result;
    }

    private static InvoiceSendResultDto skipped(Long memberId, InvoiceSkipReasonEnum reason) {
        InvoiceSendResultDto result = new InvoiceSendResultDto();
        result.setMemberId(memberId);
        result.setStatus(InvoiceSendStatusEnum.SKIPPED);
        result.setSkipReason(reason);
        return result;
    }

    private static long countWith(List<InvoiceSendResultDto> results, InvoiceSendStatusEnum status) {
        return results.stream().filter(result -> result.getStatus() == status).count();
    }

    // ---- resending ----

    private Invoice getValidInvoiceForUpdateBy(Long invoiceId) {
        return invoiceRepository.findForUpdate(invoiceId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private static void validateNotSent(Invoice invoice) {
        if (invoice.getStatus() == InvoiceStatusEnum.SENT) {
            throw new ForbiddenException(Error.INVOICE_ALREADY_SENT);
        }
    }

    // A member who has paid the city meanwhile must not get an old payment request
    private static void validateStillInDebt(long balanceCents) {
        if (balanceCents >= 0) {
            throw new ForbiddenException(Error.MEMBER_NOT_IN_DEBT);
        }
    }

    // ---- shared ----

    private static void validateHasEmail(Member member) {
        if (member.getEmail() == null) {
            throw new ForbiddenException(Error.EMAIL_MISSING);
        }
    }

    private long findBalanceIn(City city, Member member) {
        return memberBalanceRepository.findBalanceCents(member.getId(), city.getId());
    }

    private Organisation getConfiguredOrganisation(City city) {
        return validateConfigured(organisationRepository.findByCity(city.getId()));
    }

    private Organisation getConfiguredOrganisationForUpdate(City city) {
        return validateConfigured(organisationRepository.findForUpdateByCity(city.getId()));
    }

    private static Organisation validateConfigured(Optional<Organisation> organisation) {
        return organisation
                .filter(found -> found.getName() != null && found.getIban() != null)
                .orElseThrow(() -> new DataNotFoundException(Error.PAYMENT_DETAILS_NOT_SET));
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
