package ee.revkassa.service;

import java.time.LocalDate;

/**
 * What the treasurer enters for a claim.
 *
 * @param amountCents positive = the member owes; 0 and negative are allowed
 * @param dueDate     null = claimDate + revkassa.claim.due-days
 */
public record ClaimData(Long memberId, Long cityId, long amountCents, String description, LocalDate claimDate, LocalDate dueDate,
                        String source, String transactionType, String note) {
}
