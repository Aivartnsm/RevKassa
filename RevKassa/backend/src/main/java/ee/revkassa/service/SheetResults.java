package ee.revkassa.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * What the sheet's own pages calculated, to compare with the app's calculation (SheetComparison).
 *
 * @param month      the month chosen on "Igakuised tulud"
 * @param source     the source chosen there, "Kõik" = all
 * @param claimNames how many claims of each name were settled in the month
 * @param recent     by month, "yyyy-mm"
 * @param sources    by source group, as the sheet names it
 */
public record SheetResults(List<OpenClaim> openClaims, List<SettledClaim> settledClaims, List<Debt> debts, YearMonth month, String source,
                           IncomeTotals totals, Map<String, Long> claimNames, Map<String, IncomeTotals> recent,
                           Map<String, IncomeTotals> sources) {

    public record OpenClaim(String name, Long amountCents, String description, LocalDate date, Long remainingCents, String status) {
    }

    public record SettledClaim(String name, Long amountCents, String description, LocalDate date, LocalDate settledOn) {
    }

    // balanceCents: positive = a debt
    public record Debt(String name, Long openClaimCount, Long balanceCents) {
    }

    public record IncomeTotals(Long settledCents, Long receivedCents, Long differenceCents, Long settledCount) {
    }
}
