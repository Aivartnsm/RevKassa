package ee.revkassa.service;

import ee.revkassa.infrastructure.validation.Iban;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The data of one invoice email, in Estonian with Estonian formats ("27,40 €", "30.10.2026"). The lines add up to the
 * amount.
 */
public record InvoiceEmail(String to, String memberName, String number, long amountCents, LocalDate dueDate,
                           String payeeName, String iban, List<InvoiceLine> lines) {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final String LINE_FORMAT = "%-44s  %-10s %12s";
    private static final String TOTAL = "Kokku";
    private static final char MINUS = '−';
    private static final char THOUSANDS_SEPARATOR = ' ';

    public String subject() {
        return "Arve " + number + " · " + payeeName;
    }

    /** For the invoice.txt and invoice.html templates (MailTemplates). */
    public Map<String, Object> variables() {
        return Map.of(
                "memberName", memberName,
                "number", number,
                "amount", formatEuro(amountCents),
                "dueDate", formatDate(dueDate),
                "payeeName", payeeName,
                "iban", Iban.group(iban),
                "claimLines", claimLines(),
                "lines", lineRows());
    }

    // The same lines as claimLines(), as table rows for the HTML version
    private List<Map<String, Object>> lineRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        lines.forEach(line -> rows.add(row(line, false)));
        rows.add(row(total(), true));
        return rows;
    }

    private static Map<String, Object> row(InvoiceLine line, boolean isTotal) {
        return Map.of("description", line.description(),
                "dueDate", formatDate(line.dueDate()),
                "amount", formatEuro(line.amountCents()),
                "total", isTotal);
    }

    private String claimLines() {
        StringBuilder text = new StringBuilder(line("", "Tähtaeg", "Maksta"));
        lines.forEach(line -> text.append('\n').append(line(line)));
        return text.append('\n').append(line(total())).toString();
    }

    private InvoiceLine total() {
        return new InvoiceLine(TOTAL, null, amountCents);
    }

    private static String line(InvoiceLine line) {
        return line(line.description(), formatDate(line.dueDate()), formatEuro(line.amountCents()));
    }

    private static String line(String description, String dueDate, String amount) {
        return LINE_FORMAT.formatted(description, dueDate, amount);
    }

    private static String formatDate(LocalDate date) {
        return date == null ? "" : DATE.format(date);
    }

    // "−1 234,50 €" as et-EE writes it: minus sign, non-breaking space between thousands, decimal comma
    static String formatEuro(long cents) {
        long absolute = Math.abs(cents);
        StringBuilder euros = new StringBuilder(Long.toString(absolute / 100));
        for (int i = euros.length() - 3; i > 0; i -= 3) {
            euros.insert(i, THOUSANDS_SEPARATOR);
        }
        String sign = cents < 0 ? String.valueOf(MINUS) : "";
        return sign + euros + "," + "%02d".formatted(absolute % 100) + " €";
    }
}
