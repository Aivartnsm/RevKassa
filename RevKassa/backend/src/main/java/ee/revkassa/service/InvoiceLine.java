package ee.revkassa.service;

import java.time.LocalDate;

/**
 * One line of an invoice: what is left of a claim or of one month's bar purchases.
 *
 * @param dueDate     null = none (the bar)
 * @param amountCents positive = owed
 */
public record InvoiceLine(String description, LocalDate dueDate, long amountCents) {
}
