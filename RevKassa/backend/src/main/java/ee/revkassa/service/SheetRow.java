package ee.revkassa.service;

import java.time.LocalDate;

/**
 * A claim or receipt of the sheet, with its member looked up in the app.
 *
 * @param name     null = the payer is not known
 * @param memberId null = the payer is not known, or the app has no such member
 */
public record SheetRow(SheetRowKindEnum kind, int row, String name, Long memberId, long amountCents, String description, LocalDate date,
                       String source, String transactionType, String note) {

    public static SheetRow of(SheetClaim claim, Long memberId) {
        // The same words as the import writes
        String description = claim.description() == null ? SheetImportWriter.NO_DESCRIPTION : claim.description();
        return new SheetRow(SheetRowKindEnum.CLAIM, claim.row(), claim.name(), memberId, claim.amountCents(), description, claim.date(),
                claim.source(), claim.transactionType(), claim.note());
    }

    public static SheetRow of(SheetReceipt receipt, Long memberId) {
        return new SheetRow(SheetRowKindEnum.RECEIPT, receipt.row(), receipt.name(), memberId, receipt.amountCents(), receipt.description(),
                receipt.date(), receipt.source(), receipt.transactionType(), receipt.note());
    }

    public boolean isMemberKnown() {
        return name == null || memberId != null;
    }
}
