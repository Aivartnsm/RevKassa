package ee.revkassa.testdata;

import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.Comment;
import org.apache.poi.ss.usermodel.Drawing;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * A small made-up file laid out like the treasurer's sheet, with what its own pages would show. Six people:
 * <ul>
 *   <li>Kask, Anu: active unit, Tartu; partly paid</li>
 *   <li>Mänd, Uku: alumnus living in Tallinn, 30-klubi; the last claim of the sheet is theirs</li>
 *   <li>Lepp, Mati: resigned on an unknown day ("er"), no city known but paid to Swed Tallinn; prepayment</li>
 *   <li>Saar, Kai: disciplined for now ("juhtser"), no rows</li>
 *   <li>Pikk, Jaan: in no unit and without rows, so not imported</li>
 *   <li>Tundmatu, Isik: only a claim, not in the register</li>
 * </ul>
 * The differences the sheet itself is known for are in it: the receipt without a name is not calculated (two) and the
 * balances leave out the last claim (one).
 */
public class SheetFile {

    public static final String ANU = "Kask, Anu B65";
    public static final String UKU = "Mänd, Uku B65";
    public static final String MATI = "Lepp, Mati B65";
    public static final String KAI = "Saar, Kai B65";
    public static final String JAAN = "Pikk, Jaan B65";
    public static final String UNKNOWN = "Tundmatu, Isik B65";
    public static final String ANU_EMAIL = "anu-b65@example.org";

    private static final String[] PEOPLE_HEADINGS = {"names", "base_status", "email", "location", "main_ou", "sub_ou", "väljaarvamise_date",
            "kokkulepe_laekuriga", "vabastus_liikmemaks_end", "vabastus_koh_repart_end", "is_in_20_club", "first_name", "last_name", "is_alive",
            "status", "is_juhtsitud"};
    private static final String[] CLAIM_HEADINGS = {"Nimi", "Summa", "Mis / Kommentaar", "Kuupäev", "Allikas", "Tehinguliik", "Kommentaar",
            "Maksetähtaeg", "KP filter", "Kumulatiivne nõue", "Tasumata jääk", "Staatus"};
    private static final String[] RECEIPT_HEADINGS = {"Nimi", "Summa", "Mis / Kommentaar", "Kuupäev", "Allikas", "Tehinguliik", null, "KP filter",
            "Kumulatiivne laekumine", "Kasutamata laekumine / Ettemaks", "Staatus"};

    private final XSSFWorkbook workbook = new XSSFWorkbook();

    public SheetFile() {
        addPeople();
        addClaims();
        addReceipts();
        addOpenClaims();
        addSettledClaims();
        addDebts();
        addIncome();
    }

    // row and column as in the file, e.g. set("Nõuded", 4, "K", 12.5); null empties the cell
    public SheetFile set(String page, int row, String column, Object value) {
        Sheet sheet = workbook.getSheet(page);
        Row sheetRow = sheet.getRow(row - 1) != null ? sheet.getRow(row - 1) : sheet.createRow(row - 1);
        setCell(sheetRow, column.charAt(0) - 'A', value);
        return this;
    }

    public SheetFile removePage(String page) {
        workbook.removeSheetAt(workbook.getSheetIndex(page));
        return this;
    }

    public byte[] toBytes() {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.write(out);
            return withFixedTimes(out.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // The zip entries carry the time of writing: the same sheet written twice would not be the same file
    private static byte[] withFixedTimes(byte[] file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipInputStream from = new ZipInputStream(new ByteArrayInputStream(file)); ZipOutputStream to = new ZipOutputStream(out)) {
            for (ZipEntry entry = from.getNextEntry(); entry != null; entry = from.getNextEntry()) {
                ZipEntry copy = new ZipEntry(entry.getName());
                copy.setTimeLocal(LocalDate.of(2027, 1, 1).atStartOfDay());
                to.putNextEntry(copy);
                from.transferTo(to);
            }
        }
        return out.toByteArray();
    }

    private void addPeople() {
        Sheet sheet = page("Andmed", 1, PEOPLE_HEADINGS);
        add(sheet, 2, ANU, "ksv!", ANU_EMAIL, "Tallinn", "Tegevkonvent", "Tartu konvent", null, "Maksab osade kaupa", null, null, null, "Anu", "Kask",
                true, "ksv!", 0);
        add(sheet, 3, UKU, "vil!", null, "Tallinn", "Vilistlaskogu", "N/A", null, null, "x", LocalDate.of(2027, 6, 30), "Jah", "Uku", "Mänd", true,
                "vil!", 0);
        add(sheet, 4, MATI, "lihtl!", "puudub", "Muu Eesti", "Vilistlaskogu", "N/A", "?", null, null, null, null, "Mati", "Lepp", true, "er", 0);
        add(sheet, 5, KAI, "vil!", "kai-b65@example.org", "Soome", "Vilistlaskogu", "N/A", null, null, null, null, null, "Kai", "Saar", true,
                "juhtser", 1);
        add(sheet, 6, JAAN, "vil!", null, null, null, null, null, null, null, null, null, "Jaan", "Pikk", false, "vil!", 0);
    }

    private void addClaims() {
        Sheet sheet = page("Nõuded", 1, CLAIM_HEADINGS);
        add(sheet, 2, ANU, 15, "Liikmemaks", day(9, 1), "Lisatud 01.09", "09-2026", "Märkus", day(9, 22), "09-2026", 15, 0, "Tasutud");
        // Another case of the same name
        add(sheet, 3, UKU.toUpperCase(), 10, "Kommers", day(9, 5), null, "09-2026", null, day(9, 26), "09-2026", 10, 0, "Tasutud");
        add(sheet, 4, ANU, 20, "Kommers", day(9, 5), null, "09-2026", null, day(9, 26), "09-2026", 35, 10, "Osaliselt tasutud");
        add(sheet, 5, MATI, 5.5, null, day(10, 1), null, "10-2026", null, null, "10-2026", 5.5, 0, "Tasutud");
        add(sheet, 6, UNKNOWN, 7, "Õlu", day(10, 2), null, "10-2026", null, null, "10-2026", 7, 7, "Tasumata");
        add(sheet, 7, ANU, 0, "(30 klubi)", day(10, 3), null, "10-2026", null, null, "10-2026", 35, 0, "Tasutud");
        add(sheet, 8, UKU, 12.3, "Repart", day(10, 4), null, "10-2026", null, null, "10-2026", 22.3, 12.3, "Tasumata");
        addComment(sheet, 3, "Lahtri märkus");
    }

    private void addReceipts() {
        Sheet sheet = page("Laekumised", 1, RECEIPT_HEADINGS);
        add(sheet, 2, ANU, 25, "makse", day(9, 10), "Swed Tartu", "MK", "Vaata üle", "09-2026", 25, 0, "Seotud");
        add(sheet, 3, UKU, 10, "sularahas", day(9, 12), "Sularaha", null, null, "09-2026", 10, 0, "Seotud");
        add(sheet, 4, MATI, 8, "makse", day(10, 10), "Swed Tallinn", null, null, "10-2026", 8, 2.5, "Osaliselt seotud");
        add(sheet, 5, null, 3, "nimeta makse", day(10, 11), "Swed Tartu", null, null, "10-2026", null, null, null);
    }

    private void addOpenClaims() {
        Sheet sheet = page("Tasumata nõuded", 1, "Nimi", "Algne summa", "Mis / Kommentaar", "Kuupäev", "Tasumata jääk", "Staatus", "Maksetähtaeg");
        add(sheet, 2, ANU, 20, "Kommers", day(9, 5), 10, "Osaliselt tasutud", day(9, 26));
        add(sheet, 3, UNKNOWN, 7, "Õlu", day(10, 2), 7, "Tasumata", null);
        add(sheet, 4, UKU, 12.3, "Repart", day(10, 4), 12.3, "Tasumata", null);
    }

    private void addSettledClaims() {
        Sheet sheet = page("Täidetud nõuded", 1, "Nõude nimi", "Nõude tunnus", "Klient / Leping", "Nõude kuupäev", "Nõude kogusumma",
                "Täieliku tasumise kuupäev", "Täieliku tasumise kuu");
        add(sheet, 2, null, "10-2026", MATI, day(10, 1), 5.5, day(10, 10), "2026-10");
        add(sheet, 3, "(30 klubi)", "10-2026", ANU, day(10, 3), 0, day(10, 3), "2026-10");
        add(sheet, 4, "Kommers", "09-2026", UKU, day(9, 5), 10, day(9, 12), "2026-09");
        add(sheet, 5, "Liikmemaks", "09-2026", ANU, day(9, 1), 15, day(9, 10), "2026-09");
    }

    private void addDebts() {
        Sheet sheet = page("Tegevkonvendi võlad", 8, null, "Jrk", "Liikme nimi", "Staatus", "Konvent", "Lahtisi nõudeid", "Saldo (võlg / ettemaks)",
                "Üle tähtaja nõuded", "Laekuri kommentaar");
        add(sheet, 9, null, 1, ANU, "ksv!", "Tartu konvent", 1, 10, 10, null);
        add(sheet, 10, null, 2, UKU, "vil!", "Vilistlaskogu", 1, 0, 0, null);
    }

    private void addIncome() {
        Sheet sheet = page("Igakuised tulud", 10, null, "Nõude nimi", "Nõuete arv", "Tasutud kokku (€)", "% kuu tuludest", null, "Kuu",
                "Tasutud nõuded (€)", "Laekumised (€)", "Vahe (€)", "Tasutud nõuete arv");
        add(sheet, 4, null, "Vali kuu:", "2026-09", "Allikas:", "Swed Tartu");
        add(sheet, 7, null, 15, null, 25, null, 1, null, 10);
        add(sheet, 11, null, "Liikmemaks", 1, 15, 1, null, "2026-10", 5.5, 11, 5.5, 2);
        add(sheet, 12, null, null, null, null, null, null, "2026-09", 25, 35, 10, 2);
        add(sheet, 14, null, null, null, null, null, null, "Allikas", "Tasutud nõuded (€)", "Laekumised (€)", "Vahe (€)", "Tasutud nõuete arv");
        add(sheet, 15, null, null, null, null, null, null, "Swed Tartu", 15, 25, 10, 1);
        add(sheet, 16, null, null, null, null, null, null, "Swed Tallinn", 0, 0, 0, 0);
        add(sheet, 17, null, null, null, null, null, null, "Muu", 10, 10, 0, 1);
    }

    private Sheet page(String name, int headingRow, Object... headings) {
        Sheet sheet = workbook.createSheet(name);
        add(sheet, headingRow, headings);
        return sheet;
    }

    private static void add(Sheet sheet, int row, Object... values) {
        Row sheetRow = sheet.createRow(row - 1);
        List<Object> cells = Arrays.asList(values);
        for (int i = 0; i < cells.size(); i++) {
            setCell(sheetRow, i, cells.get(i));
        }
    }

    private static void setCell(Row row, int column, Object value) {
        var cell = row.createCell(column);
        switch (value) {
            case null -> cell.setBlank();
            case Number number -> cell.setCellValue(number.doubleValue());
            case Boolean flag -> cell.setCellValue(flag);
            case LocalDate date -> cell.setCellValue(date);
            default -> cell.setCellValue(value.toString());
        }
    }

    // On the amount, as the treasurer writes them
    private void addComment(Sheet sheet, int row, String text) {
        Drawing<?> drawing = sheet.createDrawingPatriarch();
        ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
        Comment comment = drawing.createCellComment(anchor);
        comment.setString(workbook.getCreationHelper().createRichTextString(text));
        sheet.getRow(row - 1).getCell(1).setCellComment(comment);
    }

    private static LocalDate day(int month, int day) {
        return LocalDate.of(2026, month, day);
    }
}
