package ee.revkassa.service;

import ee.revkassa.persistence.accountentry.AccountEntry;
import ee.revkassa.persistence.accountentry.AccountEntryRepository;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * The money ledger. post() is the only way a balance changes (only SheetImportWriter adds the rows of the treasurer's
 * sheet in bulk, by the same rule): it adds an account_entry row and changes
 * the member's balance in that city (member_balance) by the same amount in the same transaction, so a balance is always
 * the sum of the member's rows in the city. Cities never mix: a debt in one is not covered by a prepayment in another.
 * The balance is changed with one SQL statement, so parallel postings to the same member never lose an update and
 * never touch the member's own row. There is no balance limit.
 * Every row except a purchase's also makes or changes a claim or a receipt (ClaimRecorder), so a balance is always
 * receipts - claims - purchases too.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountEntryRepository accountEntryRepository;
    private final MemberBalanceRepository memberBalanceRepository;
    private final ClaimRecorder claimRecorder;
    private final Clock clock;

    /**
     * @return the member's balance in the posting's city after it
     */
    @Transactional
    public long post(AccountPosting posting) {
        AccountEntry entry = createEntry(posting);
        claimRecorder.linkTo(entry, posting.receiptDate());
        accountEntryRepository.save(entry);
        Long memberId = posting.member().getId();
        Long cityId = posting.city().getId();
        memberBalanceRepository.add(memberId, cityId, posting.amountCents());
        long balanceCents = memberBalanceRepository.findBalanceCents(memberId, cityId);
        // Ids only: amounts and balances are the member's financial data and are in the ledger anyway
        log.info("Account entry posted: entryId={}, memberId={}, cityId={}, type={}", entry.getId(), memberId, cityId, posting.type());
        return balanceCents;
    }

    private AccountEntry createEntry(AccountPosting posting) {
        AccountEntry entry = new AccountEntry();
        entry.setMember(posting.member());
        entry.setCity(posting.city());
        entry.setType(posting.type());
        entry.setAmountCents(posting.amountCents());
        entry.setPurchase(posting.purchase());
        entry.setPayment(posting.payment());
        entry.setMembershipCharge(posting.membershipCharge());
        entry.setEventParticipant(posting.eventParticipant());
        entry.setClaim(posting.claim());
        entry.setReceipt(posting.receipt());
        entry.setNote(posting.note());
        entry.setCreatedBy(posting.createdBy());
        entry.setCreatedAt(OffsetDateTime.now(clock));
        return entry;
    }
}
