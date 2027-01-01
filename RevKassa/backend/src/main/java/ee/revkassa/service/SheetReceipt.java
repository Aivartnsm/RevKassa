package ee.revkassa.service;

import java.time.LocalDate;

/**
 * One row of the sheet's page "Laekumised".
 *
 * @param row         the row number in the sheet: the receipt's place in the order
 * @param name        null = the payer is not known
 * @param unusedCents what the sheet itself calculated, like status; null = nothing there
 */
public record SheetReceipt(int row, String name, long amountCents, String description, LocalDate date, String source, String transactionType,
                           String note, Long unusedCents, String status) {
}
