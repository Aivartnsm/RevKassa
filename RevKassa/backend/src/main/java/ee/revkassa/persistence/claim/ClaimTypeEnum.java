package ee.revkassa.persistence.claim;

// Where a claim comes from: entered by the treasurer, a monthly fee, a shared cost, an event fee or the old sheet
public enum ClaimTypeEnum {
    MANUAL,
    DUES,
    REPART,
    EVENT,
    IMPORT
}
