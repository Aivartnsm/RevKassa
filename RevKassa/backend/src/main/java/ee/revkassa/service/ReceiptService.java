package ee.revkassa.service;

import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.receipt.Receipt;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * The treasurer's receipts, changed by the same rules as claims (ClaimService). A receipt of an unknown payer changes no
 * balance; once the payer is set, its whole amount goes to their balance.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReceiptService {

    private static final String CHANGED = "muudetud";
    private static final String DELETED = "kustutatud";

    private final ReceiptRepository receiptRepository;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AccountService accountService;
    private final Clock clock;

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
        if (isOf(receipt, data)) {
            fill(receipt, data);
            post(receipt, data.amountCents() - oldAmountCents, CHANGED, admin);
        } else {
            post(receipt, -oldAmountCents, CHANGED, admin);
            fill(receipt, data);
            post(receipt, data.amountCents(), CHANGED, admin);
        }
        log.info("Receipt changed: receiptId={}, memberId={}, cityId={}, adminId={}", receiptId, data.memberId(), data.cityId(), adminId);
    }

    @Transactional
    public void deleteReceipt(Long receiptId, Long version, Long adminId) {
        Receipt receipt = getValidReceiptBy(receiptId, version);
        Member admin = getValidMemberBy(adminId);
        receipt.setDeletedAt(OffsetDateTime.now(clock));
        receipt.setDeletedBy(admin);
        post(receipt, -receipt.getAmountCents(), DELETED, admin);
        log.info("Receipt deleted: receiptId={}, adminId={}", receiptId, adminId);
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
