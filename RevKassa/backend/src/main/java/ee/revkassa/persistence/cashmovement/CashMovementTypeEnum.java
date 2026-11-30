package ee.revkassa.persistence.cashmovement;

// The sign of the amount follows the type (CHECK in the database)
public enum CashMovementTypeEnum {
    // + a cash purchase
    SALE,
    // − a cash purchase undone: the money is given back from the box
    SALE_REVERSAL,
    // − taken to the bank
    WITHDRAWAL,
    // + put in, e.g. change money
    DEPOSIT,
    // ± the difference found when the box was counted
    CORRECTION
}
