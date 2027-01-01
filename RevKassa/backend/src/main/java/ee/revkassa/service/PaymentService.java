package ee.revkassa.service;

import ee.revkassa.controller.admin.payment.dto.AdminPaymentCreateRequestDto;
import ee.revkassa.controller.admin.payment.dto.AdminPaymentDto;
import ee.revkassa.controller.admin.payment.dto.PaymentConfirmRequestDto;
import ee.revkassa.controller.admin.payment.dto.PaymentRejectRequestDto;
import ee.revkassa.controller.payment.dto.PaymentCreateRequestDto;
import ee.revkassa.controller.payment.dto.PaymentDetailsDto;
import ee.revkassa.controller.payment.dto.PaymentDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.DataNotFoundException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import ee.revkassa.persistence.organisation.Organisation;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import ee.revkassa.persistence.payment.Payment;
import ee.revkassa.persistence.payment.PaymentMapper;
import ee.revkassa.persistence.payment.PaymentMethodEnum;
import ee.revkassa.persistence.payment.PaymentRepository;
import ee.revkassa.persistence.payment.PaymentStatusEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Members pay by ordinary bank transfer to the organisation's IBAN and then report the payment here. A reported payment
 * is only PENDING: the balance and the ledger stay untouched until an admin sees the money in the bank and confirms it.
 * Confirming writes exactly one PAYMENT ledger row, which makes a receipt dated the day the money arrived; what it covers
 * follows from the order of the claims, nobody chooses it. An admin may also enter a payment as confirmed at once.
 * Deciding locks the payer's member row first (the same lock order as purchases), so two decisions on one payment
 * run one after the other and the second sees the first.
 * A payment belongs to the city whose IBAN it was paid to and changes the balance there; deciding never changes the city.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    public static final int MAX_LISTED_PAYMENTS = 50;
    public static final int MAX_ADMIN_LISTED_PAYMENTS = 100;

    // Plain characters only: some banks drop or refuse others in a transfer description
    private static final String DESCRIPTION_PREFIX = "RevKassa - ";

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final OrganisationRepository organisationRepository;
    private final MemberRepository memberRepository;
    private final MemberBalanceRepository memberBalanceRepository;
    private final AccountService accountService;
    private final AuditLogService auditLogService;
    private final CityResolver cityResolver;
    private final Clock clock;

    // ---- member ----

    @Transactional(readOnly = true)
    public PaymentDetailsDto getPaymentDetails(Long memberId, String deviceToken, Long cityId) {
        Member member = getValidMemberBy(memberId);
        City city = getPaymentCity(member, deviceToken, cityId);
        Organisation organisation = getConfiguredOrganisation(city);
        return new PaymentDetailsDto(organisation.getName(), organisation.getIban(),
                DESCRIPTION_PREFIX + member.getDisplayName(), city.getId(), city.getName());
    }

    @Transactional
    public PaymentDto reportPayment(Long memberId, String deviceToken, Long cityId, PaymentCreateRequestDto request) {
        Member member = getValidMemberBy(memberId);
        Payment payment = paymentRepository.save(
                createPayment(member, getPaymentCity(member, deviceToken, cityId), request.getAmountCents(), request.getReference(),
                        PaymentStatusEnum.PENDING));
        recordInAuditLog(memberId, AuditActionEnum.PAYMENT_REPORTED, payment, null);
        log.info("Payment reported: paymentId={}, memberId={}, cityId={}", payment.getId(), memberId,
                payment.getCity().getId());
        return paymentMapper.toPaymentDto(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> getMemberPayments(Long memberId, PaymentStatusEnum status) {
        List<Payment> payments = paymentRepository.findMemberPayments(memberId, status,
                PageRequest.of(0, MAX_LISTED_PAYMENTS));
        return paymentMapper.toPaymentDtos(payments);
    }

    // ---- admin ----

    @Transactional(readOnly = true)
    public List<AdminPaymentDto> getPayments(Long cityId, PaymentStatusEnum status) {
        City city = cityResolver.getAdminCity(cityId);
        PageRequest firstPage = PageRequest.of(0, MAX_ADMIN_LISTED_PAYMENTS);
        List<Payment> payments = status == PaymentStatusEnum.PENDING
                ? paymentRepository.findPendingPayments(city.getId(), firstPage)
                : paymentRepository.findDecidedPayments(city.getId(), status, firstPage);
        return paymentMapper.toAdminPaymentDtos(payments);
    }

    @Transactional
    public AdminPaymentDto confirmPayment(Long paymentId, PaymentConfirmRequestDto request, Long adminId) {
        Member payer = getValidMemberForUpdateBy(getValidPayerIdBy(paymentId));
        Member admin = getValidMemberBy(adminId);
        Payment payment = getValidPendingPaymentBy(paymentId);
        markDecided(payment, PaymentStatusEnum.CONFIRMED, admin, null);
        LocalDate receiptDate = request == null ? null : request.getReceiptDate();
        accountService.post(AccountPosting.payment(payment, receiptDate, admin));
        recordInAuditLog(adminId, AuditActionEnum.PAYMENT_CONFIRMED, payment, receiptDate);
        log.info("Payment confirmed: paymentId={}, memberId={}, adminId={}", paymentId, payer.getId(), adminId);
        return paymentMapper.toAdminPaymentDto(payment);
    }

    @Transactional
    public AdminPaymentDto rejectPayment(Long paymentId, PaymentRejectRequestDto request, Long adminId) {
        Member payer = getValidMemberForUpdateBy(getValidPayerIdBy(paymentId));
        Member admin = getValidMemberBy(adminId);
        Payment payment = getValidPendingPaymentBy(paymentId);
        markDecided(payment, PaymentStatusEnum.REJECTED, admin, request == null ? null : clean(request.getNote()));
        recordInAuditLog(adminId, AuditActionEnum.PAYMENT_REJECTED, payment, null);
        log.info("Payment rejected: paymentId={}, memberId={}, adminId={}", paymentId, payer.getId(), adminId);
        return paymentMapper.toAdminPaymentDto(payment);
    }

    // Also for a deactivated member: a former member may still settle their debt
    @Transactional
    public AdminPaymentDto createConfirmedPayment(Long cityId, AdminPaymentCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Member payer = getValidMemberForUpdateBy(request.getMemberId());
        Member admin = getValidMemberBy(adminId);
        Payment payment = createPayment(payer, city, request.getAmountCents(), request.getReference(),
                PaymentStatusEnum.CONFIRMED);
        markDecided(payment, PaymentStatusEnum.CONFIRMED, admin, null);
        paymentRepository.save(payment);
        accountService.post(AccountPosting.payment(payment, request.getReceiptDate(), admin));
        recordInAuditLog(adminId, AuditActionEnum.PAYMENT_ENTERED, payment, request.getReceiptDate());
        log.info("Payment entered as confirmed: paymentId={}, memberId={}, cityId={}, adminId={}", payment.getId(),
                payer.getId(), city.getId(), adminId);
        return paymentMapper.toAdminPaymentDto(payment);
    }

    // ---- helpers ----

    // Named by the payer, so the log can be searched by the member's name
    private void recordInAuditLog(Long actorId, AuditActionEnum action, Payment payment, LocalDate receiptDate) {
        auditLogService.record(actorId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.PAYMENT, payment.getId(), payment.getMember().getDisplayName())
                .details(new AuditDetails()
                        .addEuro("summa", payment.getAmountCents())
                        .add("selgitus", payment.getReference())
                        .add("laekus", receiptDate == null ? null : AuditDetails.date(receiptDate))
                        .add("põhjus", payment.getDecisionNote()))
                .city(payment.getCity()));
    }

    // Used for both the IBAN shown and the reported payment, so they are always of the same city. Unlike buying, a
    // member may name any city on a tablet too: they pay each of their debts to its own city. A debt to a city that was
    // deactivated can still be settled
    private City getPaymentCity(Member member, String deviceToken, Long cityId) {
        if (cityId == null) {
            return cityResolver.getMemberCity(member, deviceToken, null);
        }
        if (memberBalanceRepository.findBalanceCents(member.getId(), cityId) != 0) {
            return cityResolver.getValidCityBy(cityId);
        }
        return cityResolver.getValidActiveCityBy(cityId);
    }

    // Until an admin has entered both, there is nowhere to pay to
    private Organisation getConfiguredOrganisation(City city) {
        return organisationRepository.findByCity(city.getId())
                .filter(organisation -> organisation.getName() != null && organisation.getIban() != null)
                .orElseThrow(() -> new DataNotFoundException(Error.PAYMENT_DETAILS_NOT_SET));
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private Payment createPayment(Member member, City city, long amountCents, String reference,
                                  PaymentStatusEnum status) {
        Payment payment = new Payment();
        payment.setMember(member);
        payment.setCity(city);
        payment.setAmountCents(amountCents);
        payment.setMethod(PaymentMethodEnum.BANK_TRANSFER);
        payment.setReference(clean(reference));
        payment.setStatus(status);
        payment.setReportedAt(OffsetDateTime.now(clock));
        return payment;
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private Long getValidPayerIdBy(Long paymentId) {
        return paymentRepository.findMemberId(paymentId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private Member getValidMemberForUpdateBy(Long memberId) {
        return memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // Read after the payer's row is locked: a parallel decision on the same payment has finished by now
    private Payment getValidPendingPaymentBy(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (payment.getStatus() != PaymentStatusEnum.PENDING) {
            throw new ForbiddenException(Error.PAYMENT_ALREADY_DECIDED);
        }
        return payment;
    }

    private void markDecided(Payment payment, PaymentStatusEnum status, Member admin, String note) {
        payment.setStatus(status);
        payment.setDecidedBy(admin);
        payment.setDecidedAt(OffsetDateTime.now(clock));
        payment.setDecisionNote(note);
    }
}
