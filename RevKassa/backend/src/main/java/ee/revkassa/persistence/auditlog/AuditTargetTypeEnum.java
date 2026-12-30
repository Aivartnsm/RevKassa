package ee.revkassa.persistence.auditlog;

// What kind of record an action was done to; target_id points into that record's table
public enum AuditTargetTypeEnum {
    ORGANISATION,
    MEMBER,
    PAYMENT,
    MEMBERSHIP_LEVEL,
    INVOICE,
    PRODUCT,
    EVENT,
    DEVICE,
    PURCHASE,
    VALVE_REPORT,
    LIBRARY_IMAGE,
    CITY,
    ROLE,
    CLAIM,
    RECEIPT,
    RECEIPT_SOURCE
}
