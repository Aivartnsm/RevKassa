package ee.revkassa.controller.admin.invoice.dto;

public enum InvoiceSkipReasonEnum {
    // Balance in the city is 0 or positive
    NOT_IN_DEBT,
    MEMBER_NOT_FOUND,
    // Nowhere to send it to
    NO_EMAIL,
    // Unexpected error, nothing was saved: sending again is safe
    ERROR
}
