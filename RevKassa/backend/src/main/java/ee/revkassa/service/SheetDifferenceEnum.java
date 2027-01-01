package ee.revkassa.service;

// What the sheet calculated differently from the app
public enum SheetDifferenceEnum {
    CLAIM_REMAINING,
    CLAIM_STATUS,
    RECEIPT_UNUSED,
    RECEIPT_STATUS,
    // In only one of the two lists
    OPEN_CLAIM,
    SETTLED_CLAIM,
    LISTED_DEBTOR,
    BALANCE,
    OPEN_CLAIM_COUNT,
    // "Igakuised tulud": the chosen month, its claim names and sources, the last 20 months
    MONTH_TOTALS,
    MONTH_CLAIM_NAME,
    MONTH_SOURCE,
    RECENT_MONTH
}
