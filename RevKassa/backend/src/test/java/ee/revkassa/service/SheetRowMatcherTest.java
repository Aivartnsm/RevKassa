package ee.revkassa.service;

import ee.revkassa.persistence.sheetimport.LedgerRow;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SheetRowMatcherTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Test
    void equalRows_arePairedByTheirCount() {
        assertThat(match(List.of(sheet(2, 1L, 1500, "Õlu", DAY), sheet(3, 1L, 1500, "Õlu", DAY), sheet(4, 1L, 1500, "Õlu", DAY)),
                List.of(app(10, 1L, 1500, "Õlu", DAY), app(11, 1L, 1500, "Õlu", DAY)))).containsExactly("2=10", "3=11", "4+");
        assertThat(match(List.of(sheet(2, 1L, 1500, "Õlu", DAY)), List.of(app(10, 1L, 1500, "Õlu", DAY), app(11, 1L, 1500, "Õlu", DAY))))
                .containsExactly("2=10", "-11");
    }

    @Test
    void oneDifference_isAChange_twoAreTwoRows() {
        List<LedgerRow> app = List.of(app(10, 1L, 1500, "Reis", DAY));

        assertThat(match(List.of(sheet(2, 1L, 1500, "Reisid", DAY)), app)).containsExactly("2~10");
        assertThat(match(List.of(sheet(2, 1L, 1600, "Reis", DAY)), app)).containsExactly("2~10");
        assertThat(match(List.of(sheet(2, 1L, 1500, "Reis", DAY.plusDays(14))), app)).containsExactly("2~10");
        assertThat(match(List.of(sheet(2, 1L, 1600, "Reisid", DAY)), app)).containsExactly("2+", "-10");
    }

    @Test
    void nextMonthsFee_isNotThisMonthsWithAnotherDate() {
        assertThat(match(List.of(sheet(2, 1L, 1500, "Liikmemaks", DAY.plusMonths(1))), List.of(app(10, 1L, 1500, "Liikmemaks", DAY))))
                .containsExactly("2+", "-10");
    }

    @Test
    void anotherMembersEqualFee_isNotTheSameRow() {
        assertThat(match(List.of(sheet(2, 2L, 1500, "Liikmemaks", DAY)), List.of(app(10, 1L, 1500, "Liikmemaks", DAY)))).containsExactly("2+", "-10");
    }

    // A changed row must not take the place of one that is there as it was
    @Test
    void sameRows_arePairedBeforeChangedOnes() {
        assertThat(match(List.of(sheet(2, 1L, 1600, "Reis", DAY), sheet(3, 1L, 1500, "Reis", DAY)), List.of(app(10, 1L, 1500, "Reis", DAY))))
                .containsExactly("3=10", "2+");
    }

    @Test
    void receipt_isComparedByItsSourceToo_andFindsItsPayer() {
        LedgerRow unknownPayer = new LedgerRow(10L, 0L, null, 1L, 10L, 1500L, "makse", DAY, null, "Swed Tartu", null, null);
        SheetRow otherSource = new SheetRow(SheetRowKindEnum.RECEIPT, 2, null, null, 1500, "makse", DAY, "Sularaha", null, null);
        SheetRow found = new SheetRow(SheetRowKindEnum.RECEIPT, 2, "Kask, Anu", 1L, 1500, "makse", DAY, "swed tartu", null, null);

        assertThat(text(SheetRowMatcher.match(SheetRowKindEnum.RECEIPT, List.of(otherSource), List.of(unknownPayer)))).containsExactly("2~10");
        assertThat(text(SheetRowMatcher.match(SheetRowKindEnum.RECEIPT, List.of(found), List.of(unknownPayer)))).containsExactly("2~10");
    }

    private static List<String> match(List<SheetRow> sheet, List<LedgerRow> app) {
        return text(SheetRowMatcher.match(SheetRowKindEnum.CLAIM, sheet, app));
    }

    // "2=10" the same, "2~10" changed, "2+" only in the sheet, "-10" only in the app
    private static List<String> text(List<SheetRowMatch> matches) {
        return matches.stream().map(match -> match.isOnlyInSheet() ? match.sheet().row() + "+" : match.isOnlyInApp() ? "-" + match.app().id()
                : match.sheet().row() + (match.same() ? "=" : "~") + match.app().id()).toList();
    }

    private static SheetRow sheet(int row, Long memberId, long amountCents, String description, LocalDate date) {
        return new SheetRow(SheetRowKindEnum.CLAIM, row, "Liige " + memberId, memberId, amountCents, description, date, null, null, null);
    }

    private static LedgerRow app(long id, Long memberId, long amountCents, String description, LocalDate date) {
        return new LedgerRow(id, 0L, memberId, 1L, id, amountCents, description, date, date, null, null, null);
    }
}
