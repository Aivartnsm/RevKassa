package ee.revkassa.persistence.auditlog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * What was done. Stored as text without a CHECK, so a new action needs no schema change; the frontend shows each in
 * Estonian (utils/auditLog.js).
 */
@Getter
@RequiredArgsConstructor
public enum AuditActionEnum {
    LOGIN(AuditCategoryEnum.AUTH),
    LOGIN_FAILED(AuditCategoryEnum.AUTH),
    LOGOUT(AuditCategoryEnum.AUTH),
    PIN_CHANGED(AuditCategoryEnum.AUTH),
    PIN_RESET(AuditCategoryEnum.AUTH),
    PASSWORD_CHANGED(AuditCategoryEnum.AUTH),
    PASSWORD_SET(AuditCategoryEnum.AUTH),
    PASSWORD_LINK_SENT(AuditCategoryEnum.AUTH),

    ORGANISATION_UPDATED(AuditCategoryEnum.ORGANISATION),

    MEMBER_CREATED(AuditCategoryEnum.MEMBER),
    MEMBER_UPDATED(AuditCategoryEnum.MEMBER),

    BALANCE_ADJUSTED(AuditCategoryEnum.BALANCE),
    SHEET_IMPORTED(AuditCategoryEnum.BALANCE),
    SHEET_ROWS_TAKEN(AuditCategoryEnum.BALANCE),
    SHEET_PARALLEL_USE_ENDED(AuditCategoryEnum.BALANCE),

    PAYMENT_REPORTED(AuditCategoryEnum.PAYMENT),
    PAYMENT_CONFIRMED(AuditCategoryEnum.PAYMENT),
    PAYMENT_REJECTED(AuditCategoryEnum.PAYMENT),
    PAYMENT_ENTERED(AuditCategoryEnum.PAYMENT),

    LEVEL_FEES_SAVED(AuditCategoryEnum.FEE),
    CLUB_FEE_SAVED(AuditCategoryEnum.FEE),
    DUES_SETTINGS_SAVED(AuditCategoryEnum.FEE),
    MEMBERSHIP_CHARGED(AuditCategoryEnum.FEE),
    MEMBERSHIP_CHARGE_WAIVED(AuditCategoryEnum.FEE),

    INVOICE_SENT(AuditCategoryEnum.INVOICE),

    PRODUCT_CREATED(AuditCategoryEnum.PRODUCT),
    PRODUCT_UPDATED(AuditCategoryEnum.PRODUCT),
    PRODUCT_IMAGE_SAVED(AuditCategoryEnum.PRODUCT),
    PRODUCT_IMAGE_DELETED(AuditCategoryEnum.PRODUCT),
    LIBRARY_IMAGE_ADDED(AuditCategoryEnum.PRODUCT),
    LIBRARY_IMAGE_RENAMED(AuditCategoryEnum.PRODUCT),
    LIBRARY_IMAGE_DELETED(AuditCategoryEnum.PRODUCT),

    DELIVERY_RECORDED(AuditCategoryEnum.STOCK),
    STOCKTAKE_RECORDED(AuditCategoryEnum.STOCK),
    WRITE_OFF_RECORDED(AuditCategoryEnum.STOCK),

    CASH_WITHDRAWN(AuditCategoryEnum.CASH),
    CASH_DEPOSITED(AuditCategoryEnum.CASH),
    CASH_COUNTED(AuditCategoryEnum.CASH),

    EVENT_CREATED(AuditCategoryEnum.EVENT),
    EVENT_UPDATED(AuditCategoryEnum.EVENT),
    EVENT_PUBLISHED(AuditCategoryEnum.EVENT),
    EVENT_UNPUBLISHED(AuditCategoryEnum.EVENT),
    EVENT_FEES_UPDATED(AuditCategoryEnum.EVENT),
    EVENT_PARTICIPANTS_ADDED(AuditCategoryEnum.EVENT),
    EVENT_SIGNED_UP(AuditCategoryEnum.EVENT),
    EVENT_FEES_CHARGED(AuditCategoryEnum.EVENT),
    EVENT_PARTICIPANT_FEE_CHANGED(AuditCategoryEnum.EVENT),
    EVENT_PARTICIPANT_REMOVED(AuditCategoryEnum.EVENT),
    EVENT_CLOSED(AuditCategoryEnum.EVENT),
    EVENT_CANCELLED(AuditCategoryEnum.EVENT),
    EVENT_BUDGET_LINE_ADDED(AuditCategoryEnum.EVENT),
    EVENT_BUDGET_LINE_UPDATED(AuditCategoryEnum.EVENT),
    EVENT_BUDGET_LINE_DELETED(AuditCategoryEnum.EVENT),

    LEVEL_CREATED(AuditCategoryEnum.LEVEL),
    LEVEL_UPDATED(AuditCategoryEnum.LEVEL),
    LEVEL_DELETED(AuditCategoryEnum.LEVEL),

    DEVICE_REGISTERED(AuditCategoryEnum.DEVICE),
    DEVICE_REVOKED(AuditCategoryEnum.DEVICE),

    VALVE_REPORTED(AuditCategoryEnum.VALVE),
    VALVE_LEVELS_SAVED(AuditCategoryEnum.VALVE),

    PURCHASE_MADE(AuditCategoryEnum.PURCHASE),
    PURCHASE_UNDONE(AuditCategoryEnum.PURCHASE),

    CITY_CREATED(AuditCategoryEnum.CITY),
    CITY_UPDATED(AuditCategoryEnum.CITY),

    ROLE_CREATED(AuditCategoryEnum.ROLE),
    ROLE_UPDATED(AuditCategoryEnum.ROLE),
    ROLE_DELETED(AuditCategoryEnum.ROLE),
    MEMBER_ROLES_SAVED(AuditCategoryEnum.ROLE),

    CLAIM_ADDED(AuditCategoryEnum.CLAIM),
    CLAIM_UPDATED(AuditCategoryEnum.CLAIM),
    CLAIM_DELETED(AuditCategoryEnum.CLAIM),

    RECEIPT_ADDED(AuditCategoryEnum.RECEIPT),
    RECEIPT_UPDATED(AuditCategoryEnum.RECEIPT),
    RECEIPT_DELETED(AuditCategoryEnum.RECEIPT),
    RECEIPT_SOURCE_CREATED(AuditCategoryEnum.RECEIPT),
    RECEIPT_SOURCE_UPDATED(AuditCategoryEnum.RECEIPT);

    private final AuditCategoryEnum category;
}
