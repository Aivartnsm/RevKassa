package ee.revkassa.service;

import java.util.List;
import java.util.Locale;

/**
 * The treasurer's sheet as read from the file, nothing matched or calculated yet.
 *
 * @param fileHash SHA-256 of the file, hex: the import must get the same file that was previewed
 */
public record SheetData(String fileHash, List<SheetPerson> people, List<SheetClaim> claims, List<SheetReceipt> receipts, SheetResults results,
                        List<SheetProblem> problems) {

    // The sheet compares names regardless of case
    public static String keyOf(String name) {
        return name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
    }
}
