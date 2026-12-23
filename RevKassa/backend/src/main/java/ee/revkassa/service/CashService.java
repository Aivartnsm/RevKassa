package ee.revkassa.service;

import ee.revkassa.controller.admin.cash.dto.CashMovementDto;
import ee.revkassa.controller.admin.cash.dto.CashMovementRequestDto;
import ee.revkassa.controller.admin.cash.dto.CashPageDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.cashmovement.CashMovement;
import ee.revkassa.persistence.cashmovement.CashMovementRepository;
import ee.revkassa.persistence.cashmovement.CashMovementTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.organisation.OrganisationRepository;
import ee.revkassa.persistence.purchase.Purchase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * The cash box: cash purchases put money in, their reversals and withdrawals to the bank take it out, a count records
 * the difference. Append only; the balance is the sum of the rows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CashService {

    public static final int PAGE_SIZE = 30;

    private final CashMovementRepository cashMovementRepository;
    private final MemberRepository memberRepository;
    private final OrganisationRepository organisationRepository;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    // Inside the purchase's transaction
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSale(Purchase purchase, Member buyer) {
        save(CashMovementTypeEnum.SALE, purchase.getTotalCents(), purchase, null, buyer);
    }

    // Inside the reversal's transaction: the money is given back from the box
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSaleReversal(Purchase purchase, Member actor) {
        save(CashMovementTypeEnum.SALE_REVERSAL, -purchase.getTotalCents(), purchase, null, actor);
    }

    /**
     * A count by a member on watch (valve), inside the valve report's transaction: the difference to what should be
     * in the box is recorded as a correction, like an admin's count. Not logged here.
     *
     * @return what should have been in the box
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long countBox(long countedCents, String note, Member counter) {
        // Until B52c/B52d give this its own city, the first city's row is the one lock
        organisationRepository.findForUpdateByCity(cityResolver.getAdminCity(null).getId());
        long balanceCents = cashMovementRepository.findBalanceCents();
        save(CashMovementTypeEnum.CORRECTION, countedCents - balanceCents, null, note, counter);
        log.info("Cash counted on watch: countedCents={}, balanceBeforeCents={}, memberId={}",
                countedCents, balanceCents, counter.getId());
        return balanceCents;
    }

    public long getBalanceCents() {
        return cashMovementRepository.findBalanceCents();
    }

    @Transactional(readOnly = true)
    public CashPageDto getCash(int page) {
        Slice<CashMovement> movements = cashMovementRepository.findNewestFirst(PageRequest.of(page, PAGE_SIZE));
        return new CashPageDto(cashMovementRepository.findBalanceCents(),
                movements.getContent().stream().map(CashService::toCashMovementDto).toList(), page, movements.hasNext());
    }

    /**
     * Admins change the box one at a time (lock on the organisation row), so a withdrawal is compared with the balance
     * another admin has not just changed.
     */
    @Transactional
    public CashPageDto addMovement(CashMovementRequestDto request, Long adminId) {
        // Until B52c/B52d give this its own city, the first city's row is the one lock
        organisationRepository.findForUpdateByCity(cityResolver.getAdminCity(null).getId());
        Member admin = memberRepository.findById(adminId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        long balanceCents = cashMovementRepository.findBalanceCents();
        long amountCents = request.getAmountCents();
        String note = request.getNote().strip();
        switch (request.getAction()) {
            case WITHDRAWAL -> {
                validatePositive(amountCents);
                if (amountCents > balanceCents) {
                    throw new BadRequestException(Error.CASH_NOT_ENOUGH);
                }
                save(CashMovementTypeEnum.WITHDRAWAL, -amountCents, null, note, admin);
                auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.CASH_WITHDRAWN).details(new AuditDetails()
                        .addEuro("summa", amountCents).add("märkus", note)));
            }
            case DEPOSIT -> {
                validatePositive(amountCents);
                save(CashMovementTypeEnum.DEPOSIT, amountCents, null, note, admin);
                auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.CASH_DEPOSITED).details(new AuditDetails()
                        .addEuro("summa", amountCents).add("märkus", note)));
            }
            // Recorded also when the count matches: the list then shows when the box was last counted
            case COUNT -> {
                save(CashMovementTypeEnum.CORRECTION, amountCents - balanceCents, null, note, admin);
                auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.CASH_COUNTED)
                        .details(describeCount(balanceCents, amountCents).add("märkus", note)));
            }
        }
        log.info("Cash movement: action={}, amountCents={}, balanceBeforeCents={}, adminId={}",
                request.getAction(), amountCents, balanceCents, adminId);
        return getCash(0);
    }

    // "loendatud 118,00 €; oodatud 120,00 €; vahe −2,00 €"
    public static AuditDetails describeCount(long expectedCents, long countedCents) {
        return new AuditDetails()
                .addEuro("loendatud", countedCents)
                .addEuro("oodatud", expectedCents)
                .addEuro("vahe", countedCents - expectedCents);
    }

    private static void validatePositive(long amountCents) {
        if (amountCents <= 0) {
            throw new BadRequestException(Error.INVALID_DATA_IN_FIELDS);
        }
    }

    private void save(CashMovementTypeEnum type, long amountCents, Purchase purchase, String note, Member createdBy) {
        CashMovement movement = new CashMovement();
        movement.setType(type);
        movement.setAmountCents(amountCents);
        movement.setPurchase(purchase);
        movement.setNote(note);
        movement.setCreatedBy(createdBy);
        movement.setCreatedAt(OffsetDateTime.now(clock));
        cashMovementRepository.save(movement);
    }

    private static CashMovementDto toCashMovementDto(CashMovement movement) {
        CashMovementDto dto = new CashMovementDto();
        dto.setMovementId(movement.getId());
        dto.setType(movement.getType());
        dto.setAmountCents(movement.getAmountCents());
        dto.setNote(movement.getNote());
        if (movement.getPurchase() != null) {
            dto.setPurchaseId(movement.getPurchase().getId());
            dto.setBuyerId(movement.getPurchase().getMember().getId());
            dto.setBuyerName(movement.getPurchase().getMember().getDisplayName());
        }
        dto.setCreatedByName(movement.getCreatedBy().getDisplayName());
        dto.setCreatedAt(movement.getCreatedAt());
        return dto;
    }
}
