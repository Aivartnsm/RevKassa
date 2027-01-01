package ee.revkassa.service;

import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckBalanceDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckBarDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckMonthDto;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.SettledMonthRow;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.receipt.ReceiptMonthRow;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.sheetimport.BarMonthRow;
import ee.revkassa.persistence.sheetimport.LedgerRow;
import ee.revkassa.persistence.sheetimport.SheetCheckRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Compares the app with a newer sheet (docs/LAEKURI-TABEL.md 11). The sheet does not know the bar or the cities, so the
 * app is counted without the bar and its cities are added up. Nothing is saved here.
 */
@Component
@RequiredArgsConstructor
public class SheetChecker {

    // The treasurer may write a month's bar debt into the sheet as one claim. The app has the purchases themselves
    private static final Pattern BAR_MONTH = Pattern.compile("baar\\s+(0?[1-9]|1[0-2])-(\\d{4})", Pattern.CASE_INSENSITIVE);
    // As many as the sheet's own page shows
    private static final int COMPARED_MONTHS = 20;

    private final ClaimRepository claimRepository;
    private final ReceiptRepository receiptRepository;
    private final MemberRepository memberRepository;
    private final CityRepository cityRepository;
    private final SheetCheckRepository sheetCheckRepository;
    private final SheetImportPlanner sheetImportPlanner;

    public SheetCheckResult check(SheetData sheet) {
        List<Member> members = memberRepository.findAllMembers();
        Map<String, Long> idsByName = members.stream().filter(member -> member.getRegisterName() != null)
                .collect(Collectors.toMap(member -> SheetData.keyOf(member.getRegisterName()), Member::getId));
        List<SheetClaim> claims = sheet.claims().stream().filter(claim -> findBarMonth(claim).isEmpty()).toList();
        List<LedgerRow> appClaims = claimRepository.findLedgerRows();
        List<LedgerRow> appReceipts = receiptRepository.findLedgerRows();
        List<SheetRow> sheetClaims = claims.stream().map(claim -> SheetRow.of(claim, idsByName.get(SheetData.keyOf(claim.name())))).toList();
        List<SheetRow> sheetReceipts = sheet.receipts().stream()
                .map(receipt -> SheetRow.of(receipt, receipt.name() == null ? null : idsByName.get(SheetData.keyOf(receipt.name())))).toList();

        List<SheetRowMatch> claimMatches = SheetRowMatcher.match(SheetRowKindEnum.CLAIM, sheetClaims, appClaims);
        List<SheetRowMatch> receiptMatches = SheetRowMatcher.match(SheetRowKindEnum.RECEIPT, sheetReceipts, appReceipts);
        List<City> cities = cityRepository.findAllActive();
        City defaultCity = sheetImportPlanner.getDefaultCity(cities);
        SheetData withoutBar = new SheetData(sheet.fileHash(), sheet.people(), claims, sheet.receipts(), sheet.results(), sheet.problems());
        Map<Long, String> names = members.stream().collect(Collectors.toMap(Member::getId,
                member -> Objects.requireNonNullElse(member.getRegisterName(), member.getDisplayName())));
        return new SheetCheckResult(
                Stream.concat(claimMatches.stream(), receiptMatches.stream()).toList(),
                names,
                findCityIds(members, appClaims, appReceipts, cities, defaultCity),
                sheet.receipts().stream().filter(receipt -> receipt.name() == null).collect(Collectors.toMap(SheetReceipt::row,
                        receipt -> SheetImportPlanner.findSourceCity(receipt.source(), cities).orElse(defaultCity).getId())),
                Stream.concat(findReordered(claimMatches).stream(), findReordered(receiptMatches).stream()).distinct()
                        .sorted(Comparator.comparing(memberId -> SheetData.keyOf(names.get(memberId)))).toList(),
                compareBalances(sheetClaims, sheetReceipts, appClaims, appReceipts, names),
                compareMonths(new SheetCalculation(withoutBar, Map.of())),
                compareBar(sheet.claims(), idsByName, names),
                sheet.problems().stream().filter(problem -> problem.kind() == SheetProblemEnum.ROW_UNREADABLE).toList());
    }

    // ---- where new rows go ----

    // Where the member already has the most rows: the city chosen at the import. Otherwise their home city
    private static Map<Long, Long> findCityIds(List<Member> members, List<LedgerRow> appClaims, List<LedgerRow> appReceipts, List<City> cities,
                                               City defaultCity) {
        Map<Long, Map<Long, Long>> rowCounts = Stream.concat(appClaims.stream(), appReceipts.stream()).filter(row -> row.memberId() != null)
                .collect(Collectors.groupingBy(LedgerRow::memberId, Collectors.groupingBy(LedgerRow::cityId, Collectors.counting())));
        List<Long> activeIds = cities.stream().map(City::getId).toList();
        Map<Long, Long> cityIds = new HashMap<>();
        for (Member member : members) {
            Long homeId = member.getHomeCity().getId();
            Map<Long, Long> counts = rowCounts.getOrDefault(member.getId(), Map.of());
            cityIds.put(member.getId(), activeIds.stream().filter(counts::containsKey)
                    .max(Comparator.comparing((Long cityId) -> counts.get(cityId)).thenComparing(homeId::equals))
                    .orElse(activeIds.contains(homeId) ? homeId : defaultCity.getId()));
        }
        return cityIds;
    }

    // ---- order ----

    private static List<Long> findReordered(List<SheetRowMatch> matches) {
        return byMember(matches).entrySet().stream().filter(entry -> !isInOrder(entry.getValue())).map(Map.Entry::getKey).toList();
    }

    /**
     * The rows that both have, each member's apart and in the sheet's order. Between members the order changes nothing.
     */
    static Map<Long, List<LedgerRow>> byMember(List<SheetRowMatch> matches) {
        Map<Long, List<LedgerRow>> rows = new LinkedHashMap<>();
        matches.stream().filter(match -> match.sheet() != null && match.app() != null && match.app().memberId() != null)
                .sorted(Comparator.comparingInt(match -> match.sheet().row()))
                .forEach(match -> rows.computeIfAbsent(match.app().memberId(), memberId -> new ArrayList<>()).add(match.app()));
        return rows;
    }

    private static boolean isInOrder(List<LedgerRow> rows) {
        for (int i = 1; i < rows.size(); i++) {
            if (rows.get(i - 1).position() > rows.get(i).position()) {
                return false;
            }
        }
        return true;
    }

    // ---- balances ----

    private static List<SheetCheckBalanceDto> compareBalances(List<SheetRow> sheetClaims, List<SheetRow> sheetReceipts, List<LedgerRow> appClaims,
                                                              List<LedgerRow> appReceipts, Map<Long, String> names) {
        Map<String, SheetCheckBalanceDto> balances = new TreeMap<>();
        // Names the app does not have; after all the others
        Function<String, SheetCheckBalanceDto> unknownOf = name -> balances.computeIfAbsent("~" + SheetData.keyOf(name),
                key -> new SheetCheckBalanceDto(null, name, 0L, 0L));
        names.forEach((memberId, name) -> balances.put(appKey(memberId, name, balances), new SheetCheckBalanceDto(memberId, name, 0L, 0L)));
        Map<Long, SheetCheckBalanceDto> byId = balances.values().stream()
                .collect(Collectors.toMap(SheetCheckBalanceDto::getMemberId, Function.identity()));
        sheetClaims.forEach(row -> addToSheet(row, row.amountCents(), byId, unknownOf));
        sheetReceipts.stream().filter(row -> row.name() != null).forEach(row -> addToSheet(row, -row.amountCents(), byId, unknownOf));
        appClaims.forEach(row -> addToApp(byId.get(row.memberId()), row.amountCents()));
        appReceipts.stream().filter(row -> row.memberId() != null).forEach(row -> addToApp(byId.get(row.memberId()), -row.amountCents()));
        return balances.values().stream().filter(balance -> !balance.getSheetCents().equals(balance.getAppCents())).toList();
    }

    // Two members without a register name may be called the same
    private static String appKey(Long memberId, String name, Map<String, SheetCheckBalanceDto> balances) {
        String key = SheetData.keyOf(name);
        return balances.containsKey(key) ? key + " " + memberId : key;
    }

    private static void addToSheet(SheetRow row, long cents, Map<Long, SheetCheckBalanceDto> byId, Function<String, SheetCheckBalanceDto> unknownOf) {
        SheetCheckBalanceDto balance = row.memberId() == null ? unknownOf.apply(row.name()) : byId.get(row.memberId());
        balance.setSheetCents(balance.getSheetCents() + cents);
    }

    private static void addToApp(SheetCheckBalanceDto balance, long cents) {
        balance.setAppCents(balance.getAppCents() + cents);
    }

    // ---- months ----

    private List<SheetCheckMonthDto> compareMonths(SheetCalculation calculation) {
        Map<String, SheetCheckMonthDto> months = new TreeMap<>(Comparator.reverseOrder());
        Function<String, SheetCheckMonthDto> monthOf = month -> months.computeIfAbsent(month, key -> new SheetCheckMonthDto(key, 0L, 0L, 0L, 0L, 0L, 0L));
        calculation.claims().stream().filter(result -> result.settledOn() != null).forEach(result -> {
            SheetCheckMonthDto month = monthOf.apply(YearMonth.from(result.settledOn()).toString());
            month.setSheetSettledCents(month.getSheetSettledCents() + result.claim().amountCents());
            month.setSheetSettledCount(month.getSheetSettledCount() + 1);
        });
        for (SettledMonthRow row : claimRepository.findSettledMonths(null, null, false)) {
            SheetCheckMonthDto month = monthOf.apply(row.getMonth());
            month.setAppSettledCents(row.getSettledCents());
            month.setAppSettledCount(row.getSettledCount());
        }
        calculation.receipts().forEach(result -> {
            SheetCheckMonthDto month = monthOf.apply(YearMonth.from(result.receipt().date()).toString());
            month.setSheetReceivedCents(month.getSheetReceivedCents() + result.receipt().amountCents());
        });
        for (ReceiptMonthRow row : receiptRepository.findMonths(null)) {
            SheetCheckMonthDto month = monthOf.apply(row.getMonth());
            month.setAppReceivedCents(month.getAppReceivedCents() + row.getReceivedCents());
        }
        return months.values().stream().limit(COMPARED_MONTHS).filter(month -> !isSame(month)).toList();
    }

    private static boolean isSame(SheetCheckMonthDto month) {
        return month.getSheetSettledCents().equals(month.getAppSettledCents()) && month.getSheetReceivedCents().equals(month.getAppReceivedCents())
                && month.getSheetSettledCount().equals(month.getAppSettledCount());
    }

    // ---- bar ----

    private List<SheetCheckBarDto> compareBar(List<SheetClaim> claims, Map<String, Long> idsByName, Map<Long, String> names) {
        Map<List<Object>, Long> appMonths = sheetCheckRepository.findBarMonths(null).stream()
                .collect(Collectors.toMap(row -> List.of(row.getMemberId(), row.getMonth()), BarMonthRow::getAmountCents));
        Map<List<String>, SheetCheckBarDto> barMonths = new TreeMap<>(Comparator.comparing((List<String> key) -> key.get(0)).thenComparing(key -> key.get(1)));
        for (SheetClaim claim : claims) {
            findBarMonth(claim).ifPresent(month -> {
                String key = SheetData.keyOf(claim.name());
                Long memberId = idsByName.get(key);
                SheetCheckBarDto bar = barMonths.computeIfAbsent(List.of(key, month), newKey -> new SheetCheckBarDto(memberId,
                        memberId == null ? claim.name() : names.get(memberId), month, 0L,
                        memberId == null ? 0L : appMonths.getOrDefault(List.<Object>of(memberId, month), 0L)));
                bar.setSheetCents(bar.getSheetCents() + claim.amountCents());
            });
        }
        return barMonths.values().stream().filter(bar -> !bar.getSheetCents().equals(bar.getAppCents())).toList();
    }

    // "Baar 12-2026" → "2026-12"
    private static Optional<String> findBarMonth(SheetClaim claim) {
        Matcher matcher = BAR_MONTH.matcher(claim.description() == null ? "" : claim.description().strip());
        return matcher.matches() ? Optional.of(YearMonth.of(Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(1))).toString())
                : Optional.empty();
    }
}
