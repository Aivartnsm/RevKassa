package ee.revkassa.persistence.receipt;

/**
 * One receipt with how much of it no claim has used yet.
 */
public interface ReceiptState {

    Long getReceiptId();

    // null = the payer is not known
    Long getMemberId();

    Long getCityId();

    Long getPosition();

    Long getAmountCents();

    // 0 when used up, otherwise between 1 and the amount
    Long getUnusedCents();

    ReceiptStatusEnum getStatus();
}
