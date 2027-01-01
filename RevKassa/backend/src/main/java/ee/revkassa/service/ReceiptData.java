package ee.revkassa.service;

import java.time.LocalDate;

/**
 * What the treasurer enters for a receipt.
 *
 * @param memberId    null = the payer is not known
 * @param amountCents positive = money for the member; negative = paid back to them
 */
public record ReceiptData(Long memberId, Long cityId, long amountCents, String description, LocalDate receiptDate, String source,
                          String transactionType, String note) {
}
