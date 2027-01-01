package ee.revkassa.service;

/**
 * @param row        the row of "Nõuded" or "Laekumised"; null when it is not about one row
 * @param name       the member's name; null when it is not about a member, or the payer is not known
 * @param label      what it is about besides the member: the claim, the month or the source
 * @param sheetValue ready to show; null = the sheet does not have it
 * @param appValue   ready to show; null = the app does not have it
 * @param expected   a known mistake of the sheet itself (docs/LAEKURI-TABEL.md 10)
 */
public record SheetDifference(SheetDifferenceEnum kind, Integer row, String name, String label, String sheetValue, String appValue,
                              boolean expected) {
}
