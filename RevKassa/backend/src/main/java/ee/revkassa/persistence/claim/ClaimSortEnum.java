package ee.revkassa.persistence.claim;

// The column the treasurer's claims are sorted by; POSITION = the order receipts cover them in
public enum ClaimSortEnum {
    POSITION,
    MEMBER,
    DESCRIPTION,
    SOURCE,
    AMOUNT,
    REMAINING,
    CLAIM_DATE,
    DUE_DATE,
    SETTLED_ON
}
