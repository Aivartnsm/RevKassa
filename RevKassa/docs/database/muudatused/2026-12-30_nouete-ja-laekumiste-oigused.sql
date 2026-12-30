-- Muudatus 2026-12-30 (B58): nõuete ja laekumiste lehed rollides ning tegevuste logis.
-- Käivita pärast 2026-12-29_nouded-ja-laekumised.sql.
-- - role_permission.page: CLAIMS, RECEIPTS, DEBTS, MONTHLY_INCOME.
-- - audit_log.category: CLAIM, RECEIPT.
-- Olemasolevad rollid, logi, nõuded ja saldod ei muutu.

BEGIN;

ALTER TABLE role_permission DROP CONSTRAINT ck_role_permission_page;
ALTER TABLE role_permission ADD CONSTRAINT ck_role_permission_page CHECK (page IN ('DASHBOARD', 'PAYMENTS', 'CASH', 'INVOICES', 'FEES', 'CLAIMS',
        'RECEIPTS', 'DEBTS', 'MONTHLY_INCOME', 'REPORTS', 'PRODUCTS', 'DELIVERY', 'STOCKTAKE', 'VALVE', 'IMAGE_LIBRARY', 'EVENTS', 'MEMBERS', 'LOGS', 'DEVICES'));

ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_category;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_category CHECK (category IN ('AUTH', 'ORGANISATION', 'MEMBER', 'BALANCE', 'PAYMENT', 'FEE',
        'INVOICE', 'PRODUCT', 'STOCK', 'CASH', 'EVENT', 'LEVEL', 'DEVICE', 'VALVE', 'PURCHASE', 'CITY', 'ROLE',
        'CLAIM', 'RECEIPT'));

COMMIT;
