package ee.revkassa.service;

import java.time.LocalDate;

/**
 * One row of the sheet's page "Nõuded".
 *
 * @param row            the row number in the sheet: the claim's place in the order
 * @param remainingCents what the sheet itself calculated, like status; null = nothing there
 */
public record SheetClaim(int row, String name, long amountCents, String description, LocalDate date, String source, String transactionType,
                         String note, Long remainingCents, String status) {
}
