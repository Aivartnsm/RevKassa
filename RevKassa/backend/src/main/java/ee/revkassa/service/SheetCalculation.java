package ee.revkassa.service;

import ee.revkassa.persistence.claim.ClaimStatusEnum;
import ee.revkassa.persistence.receipt.ReceiptStatusEnum;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The sheet's rows worked out by the app's rules without the bar (docs/LAEKURI-TABEL.md 1, 2, 4 and 6), before anything
 * is in the database. It must always give the same as ClaimRepository.findStates and ReceiptRepository.findStates with
 * withBar = false after the import; SheetImportFlowTest checks it.
 */
public final class SheetCalculation {

    // settledOn and sourceGroup: null while something remains
    public record ClaimResult(SheetClaim claim, long remainingCents, ClaimStatusEnum status, LocalDate settledOn, ReceiptGroupEnum sourceGroup) {
    }

    public record ReceiptResult(SheetReceipt receipt, long unusedCents, ReceiptStatusEnum status, ReceiptGroupEnum sourceGroup) {
    }

    private final List<ClaimResult> claims = new ArrayList<>();
    private final List<ReceiptResult> receipts = new ArrayList<>();
    // By SheetData.keyOf(name)
    private final Map<String, Long> owed = new HashMap<>();
    private final Map<String, Long> received = new HashMap<>();
    private final Map<String, ReceiptGroupEnum> sourceGroups;

    /**
     * @param sourceGroups by the source's name in lower case; others are OTHER
     */
    public SheetCalculation(SheetData sheet, Map<String, ReceiptGroupEnum> sourceGroups) {
        this.sourceGroups = sourceGroups;
        sheet.claims().forEach(claim -> owed.merge(SheetData.keyOf(claim.name()), claim.amountCents(), Long::sum));
        sheet.receipts().forEach(receipt -> received.merge(SheetData.keyOf(receipt.name()), receipt.amountCents(), Long::sum));
        Map<String, List<SheetReceipt>> receiptsByName = sheet.receipts().stream()
                .collect(Collectors.groupingBy(receipt -> SheetData.keyOf(receipt.name())));
        calculateClaims(sheet.claims(), receiptsByName);
        calculateReceipts(sheet.receipts());
    }

    public List<ClaimResult> claims() {
        return claims;
    }

    public List<ReceiptResult> receipts() {
        return receipts;
    }

    // Positive = a debt, as in the sheet
    public long balanceOf(String name) {
        String key = SheetData.keyOf(name);
        return owed.getOrDefault(key, 0L) - received.getOrDefault(key, 0L);
    }

    private void calculateClaims(List<SheetClaim> sheetClaims, Map<String, List<SheetReceipt>> receiptsByName) {
        Map<String, Long> running = new HashMap<>();
        for (SheetClaim claim : sheetClaims) {
            String key = SheetData.keyOf(claim.name());
            long owedSoFar = running.merge(key, claim.amountCents(), Long::sum);
            long remaining = leftOf(claim.amountCents(), owedSoFar, received.getOrDefault(key, 0L));
            List<SheetReceipt> ownReceipts = receiptsByName.getOrDefault(key, List.of());
            LocalDate settledOn = remaining == 0 ? findSettledOn(claim, owedSoFar, ownReceipts) : null;
            claims.add(new ClaimResult(claim, remaining, claimStatus(claim.amountCents(), remaining), settledOn,
                    settledOn == null ? null : findLastSource(ownReceipts, settledOn)));
        }
    }

    private void calculateReceipts(List<SheetReceipt> sheetReceipts) {
        Map<String, Long> running = new HashMap<>();
        for (SheetReceipt receipt : sheetReceipts) {
            String key = SheetData.keyOf(receipt.name());
            long receivedSoFar = running.merge(key, receipt.amountCents(), Long::sum);
            long unused = leftOf(receipt.amountCents(), receivedSoFar, owed.getOrDefault(key, 0L));
            receipts.add(new ReceiptResult(receipt, unused, receiptStatus(receipt.amountCents(), unused), groupOf(receipt.source())));
        }
    }

    private static long leftOf(long amountCents, long soFarCents, long coveredCents) {
        return Math.max(0, Math.min(amountCents, soFarCents - coveredCents));
    }

    private static ClaimStatusEnum claimStatus(long amountCents, long remainingCents) {
        if (remainingCents == 0) {
            return ClaimStatusEnum.SETTLED;
        }
        return remainingCents == amountCents ? ClaimStatusEnum.OPEN : ClaimStatusEnum.PARTLY_SETTLED;
    }

    private static ReceiptStatusEnum receiptStatus(long amountCents, long unusedCents) {
        if (unusedCents == 0) {
            return ReceiptStatusEnum.USED;
        }
        return unusedCents == amountCents ? ReceiptStatusEnum.PREPAYMENT : ReceiptStatusEnum.PARTLY_USED;
    }

    // The day of the first receipt that reaches the claim, or the claim's own day when that is later
    private static LocalDate findSettledOn(SheetClaim claim, long owedSoFar, List<SheetReceipt> ownReceipts) {
        long receivedSoFar = 0;
        for (SheetReceipt receipt : ownReceipts) {
            receivedSoFar += receipt.amountCents();
            if (receivedSoFar >= owedSoFar) {
                return receipt.date().isAfter(claim.date()) ? receipt.date() : claim.date();
            }
        }
        return claim.date();
    }

    private ReceiptGroupEnum findLastSource(List<SheetReceipt> ownReceipts, LocalDate settledOn) {
        return ownReceipts.reversed().stream()
                .filter(receipt -> !receipt.date().isAfter(settledOn))
                .findFirst()
                .map(receipt -> groupOf(receipt.source()))
                .orElse(ReceiptGroupEnum.OTHER);
    }

    private ReceiptGroupEnum groupOf(String source) {
        return sourceGroups.getOrDefault(SheetData.keyOf(source), ReceiptGroupEnum.OTHER);
    }
}
