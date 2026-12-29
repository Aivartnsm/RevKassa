package ee.revkassa.persistence.claim;

// Calculated, never stored. A claim of 0 or less is always SETTLED
public enum ClaimStatusEnum {
    OPEN,
    PARTLY_SETTLED,
    SETTLED
}
