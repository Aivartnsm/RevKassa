package ee.revkassa.service;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import ee.revkassa.persistence.receipt.ReceiptStatusEnum;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Compares what the sheet's own pages show with the app's calculation of the same rows, without the bar
 * (docs/LAEKURI-TABEL.md 1-6). Overdue amounts are left out: in the sheet they depend on the day it was last opened.
 */
public final class SheetComparison {

    private static final int RECENT_MONTHS = 20;

    private final SheetData sheet;
    private final SheetCalculation calculation;
    private final Map<String, SheetPerson> peopleByName;
    private final List<SheetDifference> differences = new ArrayList<>();

    private SheetComparison(SheetData sheet, SheetCalculation calculation) {
        this.sheet = sheet;
        this.calculation = calculation;
        this.peopleByName = sheet.people().stream()
                .collect(Collectors.toMap(person -> SheetData.keyOf(person.name()), Function.identity(), (first, second) -> first));
    }

    /**
     * @return the unexpected ones first
     */
    public static List<SheetDifference> compare(SheetData sheet, SheetCalculation calculation) {
        SheetComparison comparison = new SheetComparison(sheet, calculation);
        comparison.compareClaims();
        comparison.compareReceipts();
        comparison.compareOpenClaims();
        comparison.compareSettledClaims();
        comparison.compareDebts();
        comparison.compareIncome();
        return comparison.differences.stream().sorted(Comparator.comparing(SheetDifference::expected)).toList();
    }

    // ---- rows ----

    private void compareClaims() {
        for (SheetCalculation.ClaimResult result : calculation.claims()) {
            SheetClaim claim = result.claim();
            compare(SheetDifferenceEnum.CLAIM_REMAINING, claim.row(), claim.name(), claim.description(), AuditDetails.euro(claim.remainingCents()),
                    AuditDetails.euro(result.remainingCents()), false);
            compare(SheetDifferenceEnum.CLAIM_STATUS, claim.row(), claim.name(), claim.description(), claim.status(), textOf(result.status()), false);
        }
    }

    private void compareReceipts() {
        for (SheetCalculation.ReceiptResult result : calculation.receipts()) {
            SheetReceipt receipt = result.receipt();
            // The sheet calculates nothing for a receipt without a name
            boolean expected = receipt.name() == null;
            compare(SheetDifferenceEnum.RECEIPT_UNUSED, receipt.row(), receipt.name(), receipt.description(), AuditDetails.euro(receipt.unusedCents()),
                    AuditDetails.euro(result.unusedCents()), expected);
            compare(SheetDifferenceEnum.RECEIPT_STATUS, receipt.row(), receipt.name(), receipt.description(), receipt.status(),
                    textOf(result.status()), expected);
        }
    }

    // ---- lists, in which the order does not matter but the same row may be many times ----

    private record ListedClaim(String key, String label, String value) {
    }

    private void compareOpenClaims() {
        compareLists(SheetDifferenceEnum.OPEN_CLAIM,
                sheet.results().openClaims().stream()
                        .map(claim -> new ListedClaim(SheetData.keyOf(claim.name()), claimLabel(claim.description(), AuditDetails.date(claim.date())),
                                AuditDetails.euro(claim.amountCents()) + ", jääk " + AuditDetails.euro(claim.remainingCents()) + ", " + claim.status()))
                        .toList(),
                calculation.claims().stream()
                        .filter(result -> result.remainingCents() > 0 && !isResigned(result.claim().name()))
                        .map(result -> new ListedClaim(SheetData.keyOf(result.claim().name()), claimLabel(result.claim()),
                                AuditDetails.euro(result.claim().amountCents()) + ", jääk " + AuditDetails.euro(result.remainingCents()) + ", "
                                        + textOf(result.status())))
                        .toList());
    }

    private void compareSettledClaims() {
        compareLists(SheetDifferenceEnum.SETTLED_CLAIM,
                sheet.results().settledClaims().stream()
                        .map(claim -> new ListedClaim(SheetData.keyOf(claim.name()), claimLabel(claim.description(), AuditDetails.date(claim.date())),
                                AuditDetails.euro(claim.amountCents()) + ", tasutud " + AuditDetails.date(claim.settledOn())))
                        .toList(),
                calculation.claims().stream()
                        .filter(result -> result.status() == ClaimStatusEnum.SETTLED)
                        .map(result -> new ListedClaim(SheetData.keyOf(result.claim().name()), claimLabel(result.claim()),
                                AuditDetails.euro(result.claim().amountCents()) + ", tasutud " + AuditDetails.date(result.settledOn())))
                        .toList());
    }

    private void compareLists(SheetDifferenceEnum kind, List<ListedClaim> sheetClaims, List<ListedClaim> appClaims) {
        Map<ListedClaim, Integer> counts = new LinkedHashMap<>();
        sheetClaims.forEach(claim -> counts.merge(claim, 1, Integer::sum));
        appClaims.forEach(claim -> counts.merge(claim, -1, Integer::sum));
        counts.forEach((claim, count) -> {
            for (int i = 0; i < Math.abs(count); i++) {
                add(kind, null, nameOf(claim.key()), claim.label(), count > 0 ? claim.value() : null, count > 0 ? null : claim.value(), false);
            }
        });
    }

    private static String claimLabel(SheetClaim claim) {
        return claimLabel(claim.description(), AuditDetails.date(claim.date()));
    }

    private static String claimLabel(String description, String date) {
        return (description == null ? "" : description + ", ") + date;
    }

    // ---- "Tegevkonvendi võlad" ----

    private void compareDebts() {
        Map<String, SheetResults.Debt> debts = sheet.results().debts().stream()
                .collect(Collectors.toMap(debt -> SheetData.keyOf(debt.name()), Function.identity(), (first, second) -> first, LinkedHashMap::new));
        Map<String, Long> openCounts = calculation.claims().stream()
                .filter(result -> result.remainingCents() > 0)
                .collect(Collectors.groupingBy(result -> SheetData.keyOf(result.claim().name()), Collectors.counting()));
        for (SheetResults.Debt debt : debts.values()) {
            long balanceCents = calculation.balanceOf(debt.name());
            compare(SheetDifferenceEnum.BALANCE, null, debt.name(), null, AuditDetails.euro(debt.balanceCents()), AuditDetails.euro(balanceCents),
                    isWithoutLastClaim(debt, balanceCents));
            compare(SheetDifferenceEnum.OPEN_CLAIM_COUNT, null, debt.name(), null, String.valueOf(debt.openClaimCount()),
                    String.valueOf(openCounts.getOrDefault(SheetData.keyOf(debt.name()), 0L)), false);
        }
        Set<String> listed = sheet.people().stream()
                .filter(person -> isListed(person, openCounts))
                .map(person -> SheetData.keyOf(person.name()))
                .collect(Collectors.toCollection(TreeSet::new));
        debts.keySet().stream().filter(key -> !listed.contains(key))
                .forEach(key -> add(SheetDifferenceEnum.LISTED_DEBTOR, null, nameOf(key), null, "nimekirjas", null, false));
        listed.stream().filter(key -> !debts.containsKey(key))
                .forEach(key -> add(SheetDifferenceEnum.LISTED_DEBTOR, null, nameOf(key), null, null, "nimekirjas", false));
    }

    private boolean isListed(SheetPerson person, Map<String, Long> openCounts) {
        return person.belongsToUnit() && (person.isOfActiveUnit() || calculation.balanceOf(person.name()) != 0
                || openCounts.containsKey(SheetData.keyOf(person.name())));
    }

    // The sheet's balances end one row too early and leave out the last claim
    private boolean isWithoutLastClaim(SheetResults.Debt debt, long balanceCents) {
        if (sheet.claims().isEmpty() || debt.balanceCents() == null) {
            return false;
        }
        SheetClaim lastClaim = sheet.claims().getLast();
        return SheetData.keyOf(lastClaim.name()).equals(SheetData.keyOf(debt.name()))
                && balanceCents - debt.balanceCents() == lastClaim.amountCents();
    }

    // ---- "Igakuised tulud" ----

    private void compareIncome() {
        SheetResults results = sheet.results();
        if (results.month() == null) {
            add(SheetDifferenceEnum.MONTH_TOTALS, null, null, null, "kuu valimata", null, false);
            return;
        }
        String month = results.month().toString();
        ReceiptGroupEnum source = findGroup(results.source());
        compareTotals(SheetDifferenceEnum.MONTH_TOTALS, month + ", " + results.source(), results.totals(), totalsOf(results.month(), source));
        Map<String, Long> claimNames = settledIn(results.month(), source).stream()
                .collect(Collectors.groupingBy(result -> Objects.requireNonNullElse(result.claim().description(), ""), Collectors.counting()));
        claimNames.remove("");
        Set<String> names = new TreeSet<>(claimNames.keySet());
        names.addAll(results.claimNames().keySet());
        names.forEach(name -> compare(SheetDifferenceEnum.MONTH_CLAIM_NAME, null, null, name, countText(results.claimNames().get(name)),
                countText(claimNames.get(name)), false));
        results.sources().forEach((label, totals) ->
                compareTotals(SheetDifferenceEnum.MONTH_SOURCE, month + ", " + label, totals, totalsOf(results.month(), findGroup(label))));
        compareRecentMonths(results.recent());
    }

    private void compareRecentMonths(Map<String, SheetResults.IncomeTotals> sheetMonths) {
        Map<String, SheetResults.IncomeTotals> appMonths = new HashMap<>();
        calculation.claims().stream()
                .filter(result -> result.settledOn() != null)
                .map(result -> YearMonth.from(result.settledOn()))
                .distinct()
                .sorted(Comparator.reverseOrder())
                .limit(RECENT_MONTHS)
                .forEach(month -> appMonths.put(month.toString(), totalsOf(month, null)));
        Set<String> months = new TreeSet<>(appMonths.keySet());
        months.addAll(sheetMonths.keySet());
        months.forEach(month -> compareTotals(SheetDifferenceEnum.RECENT_MONTH, month, sheetMonths.get(month), appMonths.get(month)));
    }

    private List<SheetCalculation.ClaimResult> settledIn(YearMonth month, ReceiptGroupEnum source) {
        return calculation.claims().stream()
                .filter(result -> result.settledOn() != null && YearMonth.from(result.settledOn()).equals(month)
                        && (source == null || result.sourceGroup() == source))
                .toList();
    }

    // source null = all
    private SheetResults.IncomeTotals totalsOf(YearMonth month, ReceiptGroupEnum source) {
        List<SheetCalculation.ClaimResult> settled = settledIn(month, source);
        long settledCents = settled.stream().mapToLong(result -> result.claim().amountCents()).sum();
        long receivedCents = calculation.receipts().stream()
                .filter(result -> YearMonth.from(result.receipt().date()).equals(month) && (source == null || result.sourceGroup() == source))
                .mapToLong(result -> result.receipt().amountCents()).sum();
        return new SheetResults.IncomeTotals(settledCents, receivedCents, receivedCents - settledCents, (long) settled.size());
    }

    private void compareTotals(SheetDifferenceEnum kind, String label, SheetResults.IncomeTotals sheetTotals, SheetResults.IncomeTotals appTotals) {
        compare(kind, null, null, label, totalsText(sheetTotals), totalsText(appTotals), false);
    }

    private static String totalsText(SheetResults.IncomeTotals totals) {
        return totals == null ? null : "tasutud " + AuditDetails.euro(totals.settledCents()) + ", laekunud " + AuditDetails.euro(totals.receivedCents())
                + ", vahe " + AuditDetails.euro(totals.differenceCents()) + ", nõudeid " + totals.settledCount();
    }

    private static ReceiptGroupEnum findGroup(String label) {
        return switch (SheetData.keyOf(label)) {
            case "swed tartu" -> ReceiptGroupEnum.SWED_TARTU;
            case "swed tallinn" -> ReceiptGroupEnum.SWED_TALLINN;
            case "muu" -> ReceiptGroupEnum.OTHER;
            default -> null;
        };
    }

    // ---- helpers ----

    private void compare(SheetDifferenceEnum kind, Integer row, String name, String label, String sheetValue, String appValue, boolean expected) {
        if (!Objects.equals(sheetValue, appValue)) {
            add(kind, row, name, label, sheetValue, appValue, expected);
        }
    }

    private void add(SheetDifferenceEnum kind, Integer row, String name, String label, String sheetValue, String appValue, boolean expected) {
        differences.add(new SheetDifference(kind, row, name, label, sheetValue, appValue, expected));
    }

    private boolean isResigned(String name) {
        SheetPerson person = peopleByName.get(SheetData.keyOf(name));
        return person != null && person.resigned();
    }

    private String nameOf(String key) {
        SheetPerson person = peopleByName.get(key);
        return person == null ? key : person.name();
    }

    private static String countText(Long count) {
        return count == null ? null : count.toString();
    }

    private static String textOf(ClaimStatusEnum status) {
        return switch (status) {
            case OPEN -> "Tasumata";
            case PARTLY_SETTLED -> "Osaliselt tasutud";
            case SETTLED -> "Tasutud";
        };
    }

    private static String textOf(ReceiptStatusEnum status) {
        return switch (status) {
            case USED -> "Seotud";
            case PARTLY_USED -> "Osaliselt seotud";
            case PREPAYMENT -> "Ettemaks";
        };
    }
}
