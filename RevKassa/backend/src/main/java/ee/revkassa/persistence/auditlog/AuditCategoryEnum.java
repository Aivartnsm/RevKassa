package ee.revkassa.persistence.auditlog;

// The log's filter groups; the admin's "Logid" page shows them in Estonian
public enum AuditCategoryEnum {
    AUTH,
    ORGANISATION,
    MEMBER,
    BALANCE,
    PAYMENT,
    FEE,
    INVOICE,
    PRODUCT,
    STOCK,
    CASH,
    EVENT,
    LEVEL,
    DEVICE,
    VALVE,
    PURCHASE,
    CITY,
    ROLE,
    CLAIM,
    RECEIPT
}
