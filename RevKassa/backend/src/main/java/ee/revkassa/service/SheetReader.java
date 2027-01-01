package ee.revkassa.service;

import ee.revkassa.controller.admin.claim.dto.ClaimRequestDto;
import ee.revkassa.controller.admin.member.dto.AdjustmentCreateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.persistence.member.Member;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.util.CellAddress;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.model.Comments;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;

/**
 * Reads the treasurer's .xlsx (docs/LAEKURI-TABEL.md): the register, the claims, the receipts, and what the sheet's own
 * pages calculated. The file is kept only in memory and only while it is read. Columns are found by their headings; a
 * missing page or heading makes the whole file unusable.
 */
@Slf4j
@Component
public class SheetReader {

    static final String PEOPLE = "Andmed";
    static final String CLAIMS = "Nõuded";
    static final String RECEIPTS = "Laekumised";
    static final String OPEN_CLAIMS = "Tasumata nõuded";
    static final String SETTLED_CLAIMS = "Täidetud nõuded";
    static final String DEBTS = "Tegevkonvendi võlad";
    static final String INCOME = "Igakuised tulud";

    private static final List<String> PAGES = List.of(PEOPLE, CLAIMS, RECEIPTS, OPEN_CLAIMS, SETTLED_CLAIMS, DEBTS, INCOME);
    // The real file is about 65 MB unpacked; a small file that unpacks to much more is made to fill the memory
    static final long MAX_UNPACKED_BYTES = 150L * 1024 * 1024;
    private static final int DEBTS_HEADING_ROW = 8;
    private static final int INCOME_CHOICE_ROW = 4;
    private static final int INCOME_TOTALS_ROW = 7;
    private static final int INCOME_HEADING_ROW = 10;
    private static final LocalDate FIRST_DAY = LocalDate.of(1899, 12, 30);
    private static final BigDecimal MAX_DAY_NUMBER = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal CENT_TOLERANCE = new BigDecimal("0.001");
    private static final DateTimeFormatter TEXT_DATE = DateTimeFormatter.ofPattern("d.M.uuuu");
    private static final String UNLIMITED = "x";
    // Left in some cells by copying from elsewhere; PostgreSQL does not take a NUL at all
    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("[\\p{Cntrl}&&[^\n\t]]");

    public SheetData read(byte[] file) {
        try {
            validateUnpackedSize(file);
            try (OPCPackage opcPackage = OPCPackage.open(new ByteArrayInputStream(file))) {
                return read(opcPackage, hash(file));
            }
        } catch (IOException | OpenXML4JException | SAXException | ParserConfigurationException | RuntimeException e) {
            if (e instanceof BadRequestException badRequest) {
                throw badRequest;
            }
            // The type only: the message could quote the file
            log.warn("Treasurer's sheet could not be read: {}", e.getClass().getSimpleName());
            throw new BadRequestException(Error.SHEET_INVALID);
        }
    }

    private SheetData read(OPCPackage opcPackage, String fileHash) throws IOException, OpenXML4JException, SAXException, ParserConfigurationException {
        ReadOnlySharedStringsTable sharedStrings = new ReadOnlySharedStringsTable(opcPackage);
        Map<String, Page> pages = new HashMap<>();
        XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) new XSSFReader(opcPackage).getSheetsData();
        while (sheets.hasNext()) {
            try (InputStream sheet = sheets.next()) {
                String name = sheets.getSheetName().strip();
                if (PAGES.contains(name)) {
                    pages.put(name, readPage(name, sheet, sharedStrings, CLAIMS.equals(name) ? sheets.getSheetComments() : null));
                }
            }
        }
        if (!pages.keySet().containsAll(PAGES)) {
            throw new BadRequestException(Error.SHEET_INVALID);
        }
        List<SheetProblem> problems = new ArrayList<>();
        return new SheetData(fileHash, readPeople(pages.get(PEOPLE), problems), readClaims(pages.get(CLAIMS), problems),
                readReceipts(pages.get(RECEIPTS), problems), readResults(pages), problems);
    }

    // A file that unpacks to more than the limit is refused before anything of it is kept in memory
    private static void validateUnpackedSize(byte[] file) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long size = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            while (zip.getNextEntry() != null) {
                int read;
                while ((read = zip.read(buffer)) > 0) {
                    size += read;
                    if (size > MAX_UNPACKED_BYTES) {
                        throw new BadRequestException(Error.SHEET_INVALID);
                    }
                }
            }
        }
    }

    private static String hash(byte[] file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- pages ----

    private record Row(int number, Map<String, Object> cells) {
    }

    private record Page(String name, List<Row> rows, Map<String, String> columns, Map<Integer, String> comments) {

        String text(Row row, String heading) {
            return toText(row.cells().get(column(heading)));
        }

        Object value(Row row, String heading) {
            return row.cells().get(column(heading));
        }

        String column(String heading) {
            String column = columns.get(heading.toLowerCase(Locale.ROOT));
            if (column == null) {
                throw new BadRequestException(Error.SHEET_INVALID);
            }
            return column;
        }

        List<Row> dataRows() {
            return rows.stream().filter(row -> row.number() > 1).toList();
        }

        Row row(int number) {
            return rows.stream().filter(row -> row.number() == number).findFirst().orElse(new Row(number, Map.of()));
        }
    }

    private static Page readPage(String name, InputStream sheet, ReadOnlySharedStringsTable sharedStrings, Comments comments)
            throws IOException, SAXException, ParserConfigurationException {
        List<Row> rows = new ArrayList<>();
        XMLReader xmlReader = XMLHelper.newXMLReader();
        xmlReader.setContentHandler(new SheetPageHandler(sharedStrings, (number, cells) -> {
            if (!cells.isEmpty()) {
                rows.add(new Row(number, cells));
            }
        }));
        xmlReader.parse(new InputSource(sheet));
        Map<String, String> columns = new HashMap<>();
        rows.stream().filter(row -> row.number() == 1)
                .flatMap(row -> row.cells().entrySet().stream())
                .filter(cell -> cell.getValue() instanceof String)
                .forEach(cell -> columns.merge(toText(cell.getValue()).toLowerCase(Locale.ROOT), cell.getKey(), SheetReader::firstColumn));
        return new Page(name, rows, columns, toCommentsByRow(comments));
    }

    // Of two columns with the same heading the left one
    private static String firstColumn(String column, String other) {
        boolean isBefore = column.length() != other.length() ? column.length() < other.length() : column.compareTo(other) < 0;
        return isBefore ? column : other;
    }

    private static Map<Integer, String> toCommentsByRow(Comments comments) {
        Map<Integer, String> byRow = new HashMap<>();
        if (comments == null) {
            return byRow;
        }
        for (var addresses = comments.getCellAddresses(); addresses.hasNext(); ) {
            CellAddress address = addresses.next();
            String comment = toText(comments.findCellComment(address).getString().getString());
            if (comment != null) {
                byRow.merge(address.getRow() + 1, comment, (first, second) -> first + " · " + second);
            }
        }
        return byRow;
    }

    private static List<SheetPerson> readPeople(Page page, List<SheetProblem> problems) {
        List<SheetPerson> people = page.dataRows().stream()
                .filter(row -> page.text(row, "names") != null)
                .map(row -> new SheetPerson(row.number(), page.text(row, "names"), page.text(row, "first_name"), page.text(row, "last_name"),
                        page.text(row, "email"), page.text(row, "status"), page.text(row, "base_status"), page.text(row, "main_ou"),
                        page.text(row, "sub_ou"), page.text(row, "location"), page.text(row, "väljaarvamise_date") != null,
                        toDate(page.value(row, "väljaarvamise_date")), isYes(page.value(row, "is_alive")), isYes(page.value(row, "is_in_20_club")),
                        isYes(page.value(row, "is_juhtsitud")), page.text(row, "kokkulepe_laekuriga"),
                        readExemption(page, row, "vabastus_liikmemaks_end", problems), readExemption(page, row, "vabastus_koh_repart_end", problems)))
                .toList();
        people.stream().collect(Collectors.groupingBy(person -> SheetData.keyOf(person.name()))).values().stream()
                .filter(sameName -> sameName.size() > 1)
                .flatMap(List::stream)
                .forEach(person -> problems.add(new SheetProblem(SheetProblemEnum.NAME_REPEATED, PEOPLE, person.row(), person.name())));
        return people;
    }

    private static LocalDate readExemption(Page page, Row row, String heading, List<SheetProblem> problems) {
        String text = page.text(row, heading);
        if (text == null) {
            return null;
        }
        LocalDate until = UNLIMITED.equalsIgnoreCase(text) ? Member.UNLIMITED : toDate(page.value(row, heading));
        if (until == null) {
            problems.add(new SheetProblem(SheetProblemEnum.EXEMPTION_UNREADABLE, PEOPLE, row.number(), page.text(row, "names")));
        }
        return until;
    }

    private static List<SheetClaim> readClaims(Page page, List<SheetProblem> problems) {
        List<SheetClaim> claims = new ArrayList<>();
        for (Row row : page.dataRows()) {
            if (isEntered(page, row)) {
                Long amountCents = toCents(page.value(row, "Summa"));
                LocalDate date = toDate(page.value(row, "Kuupäev"));
                String name = page.text(row, "Nimi");
                if (name == null || isUnreadable(amountCents, date)) {
                    problems.add(new SheetProblem(SheetProblemEnum.ROW_UNREADABLE, CLAIMS, row.number(), name));
                } else {
                    claims.add(new SheetClaim(row.number(), name, amountCents, page.text(row, "Mis / Kommentaar"), date, page.text(row, "Allikas"),
                            page.text(row, "Tehinguliik"), join(page.text(row, "Kommentaar"), page.comments().get(row.number())),
                            toCents(page.value(row, "Tasumata jääk")), page.text(row, "Staatus")));
                }
            }
        }
        return claims;
    }

    private static List<SheetReceipt> readReceipts(Page page, List<SheetProblem> problems) {
        // The column of comments has no heading: it is the one after "Tehinguliik"
        String noteColumn = nextColumn(page.column("Tehinguliik"));
        boolean hasNotes = !page.columns().containsValue(noteColumn);
        List<SheetReceipt> receipts = new ArrayList<>();
        for (Row row : page.dataRows()) {
            if (isEntered(page, row)) {
                Long amountCents = toCents(page.value(row, "Summa"));
                LocalDate date = toDate(page.value(row, "Kuupäev"));
                String name = page.text(row, "Nimi");
                if (isUnreadable(amountCents, date)) {
                    problems.add(new SheetProblem(SheetProblemEnum.ROW_UNREADABLE, RECEIPTS, row.number(), name));
                } else {
                    receipts.add(new SheetReceipt(row.number(), name, amountCents, page.text(row, "Mis / Kommentaar"), date,
                            page.text(row, "Allikas"), page.text(row, "Tehinguliik"), hasNotes ? toText(row.cells().get(noteColumn)) : null,
                            toCents(page.value(row, "Kasutamata laekumine / Ettemaks")), page.text(row, "Staatus")));
                }
            }
        }
        return receipts;
    }

    // Rows below the last entry may still hold formulas
    private static boolean isEntered(Page page, Row row) {
        return Stream.of("Nimi", "Summa", "Mis / Kommentaar", "Kuupäev").anyMatch(heading -> page.text(row, heading) != null);
    }

    private static boolean isUnreadable(Long amountCents, LocalDate date) {
        return amountCents == null || Math.abs(amountCents) > AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS
                || date == null || !ClaimRequestDto.isInRange(date);
    }

    private static String nextColumn(String column) {
        return column.substring(0, column.length() - 1) + (char) (column.charAt(column.length() - 1) + 1);
    }

    private static String join(String note, String comment) {
        if (note == null || comment == null) {
            return note == null ? comment : note;
        }
        return note + " · " + comment;
    }

    // ---- what the sheet calculated ----

    private static SheetResults readResults(Map<String, Page> pages) {
        Page income = pages.get(INCOME);
        validateHeading(income, INCOME_HEADING_ROW, "B", "Nõude nimi");
        validateHeading(income, INCOME_HEADING_ROW, "G", "Kuu");
        Row choice = income.row(INCOME_CHOICE_ROW);
        Row totals = income.row(INCOME_TOTALS_ROW);
        Map<String, Long> claimNames = new LinkedHashMap<>();
        Map<String, SheetResults.IncomeTotals> recent = new LinkedHashMap<>();
        Map<String, SheetResults.IncomeTotals> sources = new LinkedHashMap<>();
        for (Row row : income.rows()) {
            if (row.number() > INCOME_HEADING_ROW) {
                addClaimName(row, claimNames);
                addTotals(row, recent, sources);
            }
        }
        return new SheetResults(readOpenClaims(pages.get(OPEN_CLAIMS)), readSettledClaims(pages.get(SETTLED_CLAIMS)), readDebts(pages.get(DEBTS)),
                toMonth(toText(choice.cells().get("C"))), toText(choice.cells().get("E")),
                new SheetResults.IncomeTotals(toCents(totals.cells().get("B")), toCents(totals.cells().get("D")), toCents(totals.cells().get("H")),
                        toCount(totals.cells().get("F"))),
                claimNames, recent, sources);
    }

    private static void addClaimName(Row row, Map<String, Long> claimNames) {
        String name = toText(row.cells().get("B"));
        Long count = toCount(row.cells().get("C"));
        if (name != null && count != null) {
            claimNames.merge(name, count, Long::sum);
        }
    }

    // Under each other: the months, a heading, the source groups
    private static void addTotals(Row row, Map<String, SheetResults.IncomeTotals> recent, Map<String, SheetResults.IncomeTotals> sources) {
        String label = toText(row.cells().get("G"));
        Long count = toCount(row.cells().get("K"));
        if (label != null && count != null) {
            (toMonth(label) == null ? sources : recent).put(label, new SheetResults.IncomeTotals(toCents(row.cells().get("H")),
                    toCents(row.cells().get("I")), toCents(row.cells().get("J")), count));
        }
    }

    private static List<SheetResults.OpenClaim> readOpenClaims(Page page) {
        return page.dataRows().stream()
                .filter(row -> page.text(row, "Nimi") != null && toCents(page.value(row, "Algne summa")) != null)
                .map(row -> new SheetResults.OpenClaim(page.text(row, "Nimi"), toCents(page.value(row, "Algne summa")),
                        page.text(row, "Mis / Kommentaar"), toDate(page.value(row, "Kuupäev")), toCents(page.value(row, "Tasumata jääk")),
                        page.text(row, "Staatus")))
                .toList();
    }

    private static List<SheetResults.SettledClaim> readSettledClaims(Page page) {
        return page.dataRows().stream()
                .filter(row -> toCents(page.value(row, "Nõude kogusumma")) != null)
                .map(row -> new SheetResults.SettledClaim(page.text(row, "Klient / Leping"), toCents(page.value(row, "Nõude kogusumma")),
                        page.text(row, "Nõude nimi"), toDate(page.value(row, "Nõude kuupäev")), toDate(page.value(row, "Täieliku tasumise kuupäev"))))
                .toList();
    }

    private static List<SheetResults.Debt> readDebts(Page page) {
        validateHeading(page, DEBTS_HEADING_ROW, "C", "Liikme nimi");
        return page.rows().stream()
                .filter(row -> row.number() > DEBTS_HEADING_ROW && toText(row.cells().get("C")) != null && toCents(row.cells().get("G")) != null)
                .map(row -> new SheetResults.Debt(toText(row.cells().get("C")), toCount(row.cells().get("F")), toCents(row.cells().get("G"))))
                .toList();
    }

    private static void validateHeading(Page page, int row, String column, String heading) {
        if (!heading.equalsIgnoreCase(toText(page.row(row).cells().get(column)))) {
            throw new BadRequestException(Error.SHEET_INVALID);
        }
    }

    // ---- cells ----

    private static String toText(Object value) {
        String text = switch (value) {
            case null -> "";
            case BigDecimal number -> number.stripTrailingZeros().toPlainString();
            default -> CONTROL_CHARACTERS.matcher(value.toString()).replaceAll("");
        };
        return text.isBlank() ? null : text.strip();
    }

    // null = not an amount in whole cents
    private static Long toCents(Object value) {
        if (!(value instanceof BigDecimal euros)) {
            return null;
        }
        BigDecimal cents = euros.movePointRight(2);
        BigDecimal wholeCents = cents.setScale(0, RoundingMode.HALF_UP);
        // Excel keeps 12,30 as 12.300000000000001
        boolean isWhole = cents.subtract(wholeCents).abs().compareTo(CENT_TOLERANCE) <= 0;
        return isWhole && wholeCents.precision() <= 15 ? wholeCents.longValueExact() : null;
    }

    private static Long toCount(Object value) {
        return value instanceof BigDecimal number && number.precision() - number.scale() <= 15 ? Long.valueOf(number.longValue()) : null;
    }

    // Excel's day number, or a date typed as text
    private static LocalDate toDate(Object value) {
        if (value instanceof BigDecimal day) {
            return day.signum() > 0 && day.compareTo(MAX_DAY_NUMBER) < 0 ? FIRST_DAY.plusDays(day.longValue()) : null;
        }
        if (value instanceof String text) {
            try {
                return LocalDate.parse(text.strip(), TEXT_DATE);
            } catch (DateTimeException e) {
                return null;
            }
        }
        return null;
    }

    private static YearMonth toMonth(String text) {
        try {
            return text == null ? null : YearMonth.parse(text);
        } catch (DateTimeException e) {
            return null;
        }
    }

    // true, 1 or "Jah"
    private static boolean isYes(Object value) {
        return switch (value) {
            case Boolean flag -> flag;
            case BigDecimal number -> number.signum() != 0;
            case String text -> text.strip().equalsIgnoreCase("jah");
            case null, default -> false;
        };
    }
}
