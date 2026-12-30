package ee.revkassa.persistence.receipt;

// The column the treasurer's receipts are sorted by; POSITION = the order they are used in
public enum ReceiptSortEnum {
    POSITION,
    MEMBER,
    DESCRIPTION,
    SOURCE,
    AMOUNT,
    UNUSED,
    RECEIPT_DATE
}
