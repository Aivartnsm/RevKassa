package ee.revkassa.service;

import ee.revkassa.infrastructure.config.ClockConfig;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Builds the details text of an activity log line in Estonian, as the admin reads it, e.g.
 * "hind 2,50 € → 2,80 €; aktiivne jah → ei". Only fields that changed are listed; secrets are never given to it.
 */
public final class AuditDetails {

    private static final String SEPARATOR = "; ";
    private static final String ARROW = " → ";
    private static final String EMPTY = "–";
    private static final int MAX_VALUE_LENGTH = 120;
    private static final int MAX_LENGTH = 2000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final List<String> parts = new ArrayList<>();

    public AuditDetails change(String label, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            parts.add(label + " " + text(before) + ARROW + text(after));
        }
        return this;
    }

    public AuditDetails changeEuro(String label, Long beforeCents, Long afterCents) {
        if (!Objects.equals(beforeCents, afterCents)) {
            parts.add(label + " " + euro(beforeCents) + ARROW + euro(afterCents));
        }
        return this;
    }

    public AuditDetails add(String label, Object value) {
        if (value != null) {
            parts.add(label + " " + text(value));
        }
        return this;
    }

    public AuditDetails addEuro(String label, Long cents) {
        if (cents != null) {
            parts.add(label + " " + euro(cents));
        }
        return this;
    }

    public AuditDetails addText(String text) {
        if (text != null && !text.isBlank()) {
            parts.add(shorten(text.strip()));
        }
        return this;
    }

    // null when nothing was added, so an empty change leaves no details
    public String build() {
        if (parts.isEmpty()) {
            return null;
        }
        String details = String.join(SEPARATOR, parts);
        return details.length() <= MAX_LENGTH ? details : details.substring(0, MAX_LENGTH - 1) + "…";
    }

    // "01.2027", the month a fee starts from
    public static String month(YearMonth month) {
        return "%02d.%d".formatted(month.getMonthValue(), month.getYear());
    }

    // "24.12.2026 18:00" in club time
    public static String time(OffsetDateTime time) {
        return time == null ? EMPTY : time.atZoneSameInstant(ClockConfig.APP_ZONE).format(TIME);
    }

    // "31.12.2026"; null stays null, so an empty date reads like any other empty value
    public static String date(LocalDate date) {
        return date == null ? null : date.format(DATE);
    }

    public static String euro(Long cents) {
        return cents == null ? EMPTY : InvoiceEmail.formatEuro(cents);
    }

    private static String text(Object value) {
        if (value == null) {
            return EMPTY;
        }
        if (value instanceof Boolean flag) {
            return flag ? "jah" : "ei";
        }
        String text = value.toString().strip();
        return text.isEmpty() ? EMPTY : shorten(text);
    }

    private static String shorten(String text) {
        return text.length() <= MAX_VALUE_LENGTH ? text : text.substring(0, MAX_VALUE_LENGTH - 1) + "…";
    }
}
