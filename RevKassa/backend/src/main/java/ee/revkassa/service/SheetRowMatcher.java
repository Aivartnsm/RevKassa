package ee.revkassa.service;

import ee.revkassa.persistence.sheetimport.LedgerRow;

import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Finds the same claims, or the same receipts, in the sheet and the app. Neither knows the other's row by a number, so a
 * row is known by its member, amount, date and text; equal rows are paired by their count, in order. What is left over is
 * then paired when only one of those differs: that row was changed. A row with two differences is two rows.
 * For a receipt the source is compared too, as the monthly income depends on it. Other texts are not.
 */
public final class SheetRowMatcher {

    // Next month's fee has the same member, amount and text, and is not the same fee with another date
    private static final int MAX_MOVED_DAYS = 14;

    private final SheetRowKindEnum kind;
    private final List<SheetRow> sheetRows;
    private final List<LedgerRow> appRows;
    private final List<SheetRowMatch> matches = new ArrayList<>();

    private SheetRowMatcher(SheetRowKindEnum kind, List<SheetRow> sheetRows, List<LedgerRow> appRows) {
        this.kind = kind;
        this.sheetRows = new ArrayList<>(sheetRows);
        this.appRows = new ArrayList<>(appRows);
    }

    /**
     * @param sheetRows in the order of the sheet
     * @param appRows   in the order of position
     */
    public static List<SheetRowMatch> match(SheetRowKindEnum kind, List<SheetRow> sheetRows, List<LedgerRow> appRows) {
        SheetRowMatcher matcher = new SheetRowMatcher(kind, sheetRows, appRows);
        matcher.pair(true, row -> key(memberKey(row), row.amountCents(), row.date(), row.description(), matcher.sourceKey(row.source())),
                row -> key(memberKey(row), row.amountCents(), row.date(), row.description(), matcher.sourceKey(row.source())));
        // Only the source, the text, the amount, the date, the payer
        matcher.pair(false, row -> key(memberKey(row), row.amountCents(), row.date(), row.description()),
                row -> key(memberKey(row), row.amountCents(), row.date(), row.description()));
        matcher.pair(false, row -> key(memberKey(row), row.amountCents(), row.date()), row -> key(memberKey(row), row.amountCents(), row.date()));
        matcher.pair(false, row -> key(memberKey(row), row.date(), row.description()), row -> key(memberKey(row), row.date(), row.description()));
        matcher.pairMovedDates();
        matcher.pairFoundPayers();
        matcher.sheetRows.forEach(row -> matcher.matches.add(new SheetRowMatch(kind, row, null, false)));
        matcher.appRows.forEach(row -> matcher.matches.add(new SheetRowMatch(kind, null, row, false)));
        return matcher.matches;
    }

    // Each row of the sheet takes the first free row of the app with the same key
    private void pair(boolean same, Function<SheetRow, List<Object>> sheetKey, Function<LedgerRow, List<Object>> appKey) {
        Map<List<Object>, Deque<LedgerRow>> free = new HashMap<>();
        appRows.forEach(row -> free.computeIfAbsent(appKey.apply(row), key -> new ArrayDeque<>()).add(row));
        List<LedgerRow> taken = new ArrayList<>();
        for (Iterator<SheetRow> rows = sheetRows.iterator(); rows.hasNext(); ) {
            SheetRow row = rows.next();
            LedgerRow found = free.getOrDefault(sheetKey.apply(row), new ArrayDeque<>()).poll();
            if (found != null) {
                matches.add(new SheetRowMatch(kind, row, found, same));
                taken.add(found);
                rows.remove();
            }
        }
        removeFromApp(taken);
    }

    private void pairMovedDates() {
        pairFirst((row, candidate) -> memberKey(row).equals(memberKey(candidate)) && row.amountCents() == candidate.amountCents()
                && Objects.equals(row.description(), candidate.description())
                && Math.abs(ChronoUnit.DAYS.between(row.date(), candidate.date())) <= MAX_MOVED_DAYS);
    }

    // One side does not know who paid. Between two known members it is not the same row: a month's fees are all alike
    private void pairFoundPayers() {
        pairFirst((row, candidate) -> (row.name() == null) != (candidate.memberId() == null) && row.amountCents() == candidate.amountCents()
                && row.date().equals(candidate.date()) && Objects.equals(row.description(), candidate.description()));
    }

    private interface Likeness {
        boolean isSameRow(SheetRow row, LedgerRow candidate);
    }

    private void pairFirst(Likeness likeness) {
        for (Iterator<SheetRow> rows = sheetRows.iterator(); rows.hasNext(); ) {
            SheetRow row = rows.next();
            appRows.stream().filter(candidate -> likeness.isSameRow(row, candidate)).findFirst().ifPresent(found -> {
                matches.add(new SheetRowMatch(kind, row, found, false));
                appRows.remove(found);
                rows.remove();
            });
        }
    }

    private void removeFromApp(List<LedgerRow> taken) {
        List<Long> takenIds = taken.stream().map(LedgerRow::id).sorted().toList();
        appRows.removeIf(row -> Collections.binarySearch(takenIds, row.id()) >= 0);
    }

    // A name the app does not have is nobody's row there
    private static Object memberKey(SheetRow row) {
        if (row.name() == null) {
            return "";
        }
        return row.memberId() == null ? "?" + SheetData.keyOf(row.name()) : row.memberId();
    }

    private static Object memberKey(LedgerRow row) {
        return row.memberId() == null ? "" : row.memberId();
    }

    private String sourceKey(String source) {
        return kind == SheetRowKindEnum.RECEIPT ? SheetData.keyOf(source) : "";
    }

    private static List<Object> key(Object... values) {
        return Arrays.asList(values);
    }
}
