package ee.revkassa.persistence.purchase;

// How a purchase is paid: from the member's balance, or in cash into the cash box (the balance does not change)
public enum PaymentMethodEnum {
    BALANCE,
    CASH
}
