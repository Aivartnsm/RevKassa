package ee.revkassa.persistence.sheetimport;

import java.time.LocalDate;

/**
 * A claim or a receipt of the app, as it is compared with the treasurer's sheet.
 *
 * @param memberId null = a receipt of an unknown payer
 * @param dueDate  null for a receipt
 */
public record LedgerRow(Long id, Long version, Long memberId, Long cityId, Long position, Long amountCents, String description, LocalDate date,
                        LocalDate dueDate, String source, String transactionType, String note) {
}
