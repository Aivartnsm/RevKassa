package ee.revkassa.persistence.receipt;

// Calculated, never stored: how much of the receipt already covers claims. PREPAYMENT = none of it
public enum ReceiptStatusEnum {
    USED,
    PARTLY_USED,
    PREPAYMENT
}
