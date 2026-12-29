package ee.revkassa.service;

import ee.revkassa.controller.me.dto.AccountEntryDto;
import ee.revkassa.controller.me.dto.AccountEntryPageDto;
import ee.revkassa.persistence.accountentry.AccountEntry;
import ee.revkassa.persistence.accountentry.AccountEntryMapper;
import ee.revkassa.persistence.accountentry.AccountEntryRepository;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.purchaseline.PurchaseLine;
import ee.revkassa.persistence.purchaseline.PurchaseLineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * A member's balance history: the ledger rows newest first, each with a description in Estonian, as the member reads it
 * in the app (and later in invoice emails).
 */
@Service
@RequiredArgsConstructor
public class AccountEntryService {

    public static final int PAGE_SIZE = 20;

    private static final String LINE_SEPARATOR = ", ";
    private static final String NOTE_SEPARATOR = " · ";
    // "oktoober 2026"
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("et"));
    private static final String REVERSED_PURCHASE = "Tagasivõetud ost: ";
    private static final String PAYMENT = "Makse";
    private static final String ADJUSTMENT = "Parandus";
    private static final String MEMBERSHIP_FEE = "Liikmemaks";
    private static final String MEMBERSHIP_FEE_WAIVER = "Liikmemaksu tühistus";
    private static final String CLUB_FEE = "Klubitasu";
    private static final String CLUB_FEE_WAIVER = "Klubitasu tühistus";
    private static final String EVENT_FEE = "Ürituse tasu";
    private static final String EVENT_FEE_REVERSAL = "Ürituse tasu tagastus";
    private static final String CLAIM = "Nõue";
    private static final String RECEIPT = "Laekumine";

    private final AccountEntryRepository accountEntryRepository;
    private final AccountEntryMapper accountEntryMapper;
    private final PurchaseLineRepository purchaseLineRepository;
    private final CityResolver cityResolver;

    /**
     * @param cityId only that city's rows (also an inactive city's: the history stays readable); null = every city's
     */
    @Transactional(readOnly = true)
    public AccountEntryPageDto getMemberEntries(Long memberId, Long cityId, int page) {
        if (cityId != null) {
            cityResolver.getValidCityBy(cityId);
        }
        Slice<AccountEntry> entries = accountEntryRepository.findMemberEntries(memberId, cityId, PageRequest.of(page, PAGE_SIZE));
        return new AccountEntryPageDto(toAccountEntryDtos(entries.getContent()), page, entries.hasNext());
    }

    /**
     * The member's rows in one city after one moment up to and including another, oldest first, described as in the app.
     * Used for the balance lines of an invoice.
     */
    @Transactional(readOnly = true)
    public List<AccountEntryDto> getMemberEntriesBetween(Long memberId, Long cityId, OffsetDateTime after, OffsetDateTime until) {
        return toAccountEntryDtos(accountEntryRepository.findMemberEntriesBetween(memberId, cityId, after, until));
    }

    private List<AccountEntryDto> toAccountEntryDtos(List<AccountEntry> entries) {
        Map<Long, String> purchaseDescriptions = describePurchasesOf(entries);
        return entries.stream()
                .map(entry -> toAccountEntryDto(entry, purchaseDescriptions))
                .toList();
    }

    // All lines of the page's purchases in one query: "2 × Saku Originaal, 1 × Õllenaut IPA" per purchase id
    private Map<Long, String> describePurchasesOf(List<AccountEntry> entries) {
        List<Long> purchaseIds = entries.stream()
                .map(AccountEntry::getPurchase)
                .filter(Objects::nonNull)
                .map(Purchase::getId)
                .distinct()
                .toList();
        if (purchaseIds.isEmpty()) {
            return Map.of();
        }
        return purchaseLineRepository.findAllByPurchaseIds(purchaseIds).stream()
                .collect(Collectors.groupingBy(line -> line.getPurchase().getId(),
                        Collectors.mapping(AccountEntryService::describeLine, Collectors.joining(LINE_SEPARATOR))));
    }

    private static String describeLine(PurchaseLine line) {
        return line.getQuantity() + " × " + line.getProduct().getName();
    }

    private AccountEntryDto toAccountEntryDto(AccountEntry entry, Map<Long, String> purchaseDescriptions) {
        AccountEntryDto dto = accountEntryMapper.toAccountEntryDto(entry);
        dto.setDescription(describe(entry, purchaseDescriptions));
        return dto;
    }

    private static String describe(AccountEntry entry, Map<Long, String> purchaseDescriptions) {
        return switch (entry.getType()) {
            case PURCHASE -> purchaseDescriptions.get(entry.getPurchase().getId());
            case PURCHASE_REVERSAL -> REVERSED_PURCHASE + purchaseDescriptions.get(entry.getPurchase().getId());
            case PAYMENT -> PAYMENT + NOTE_SEPARATOR + entry.getPayment().getMethod().getDescription();
            case ADJUSTMENT -> withNote(ADJUSTMENT, entry.getNote());
            case MEMBERSHIP_FEE -> (isClubFee(entry) ? CLUB_FEE : MEMBERSHIP_FEE) + NOTE_SEPARATOR + monthOf(entry);
            case MEMBERSHIP_FEE_WAIVER -> withNote((isClubFee(entry) ? CLUB_FEE_WAIVER : MEMBERSHIP_FEE_WAIVER)
                    + NOTE_SEPARATOR + monthOf(entry), entry.getNote());
            case EVENT_FEE -> withNote(EVENT_FEE + NOTE_SEPARATOR + eventOf(entry), entry.getNote());
            case EVENT_FEE_REVERSAL -> withNote(EVENT_FEE_REVERSAL + NOTE_SEPARATOR + eventOf(entry), entry.getNote());
            case CLAIM -> withNote(withNote(CLAIM, entry.getClaim().getDescription()), entry.getNote());
            case RECEIPT -> withNote(withNote(RECEIPT, entry.getReceipt().getDescription()), entry.getNote());
        };
    }

    private static boolean isClubFee(AccountEntry entry) {
        return entry.getMembershipCharge().getClubFee();
    }

    private static String monthOf(AccountEntry entry) {
        return MONTH_FORMAT.format(entry.getMembershipCharge().getMonth());
    }

    private static String eventOf(AccountEntry entry) {
        return entry.getEventParticipant().getEvent().getName();
    }

    private static String withNote(String text, String note) {
        return note == null ? text : text + NOTE_SEPARATOR + note;
    }
}
