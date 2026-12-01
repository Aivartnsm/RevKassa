-- Muudatus 2026-12-01 (B46): tegevuste logi.
-- - audit_log: kes, millal, mida ja millega tegi (ainult lisatav). Logi algab selle muudatusega; varasemaid
--   sündmusi tagantjärele ei looda.
-- Andmeid ei kao.

BEGIN;

-- Table: audit_log (tegevuste logi, ainult lisatav). Who did what with what; written in the same transaction as the
-- change (logins in their own). actor null = the system (e.g. the monthly fee job) or an unknown person (failed login).
-- The names are copied, so the log keeps reading the same after a rename.
CREATE TABLE audit_log (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    created_at   timestamptz NOT NULL DEFAULT now(),
    actor_id     bigint,
    actor_name   text,
    login_method text,
    category     text        NOT NULL,
    action       text        NOT NULL,
    target_type  text,
    target_id    bigint,
    target_name  text,
    details      text,
    CONSTRAINT audit_log_pk PRIMARY KEY (id),
    CONSTRAINT ck_audit_log_category CHECK (category IN ('AUTH', 'ORGANISATION', 'MEMBER', 'BALANCE', 'PAYMENT', 'FEE',
        'INVOICE', 'PRODUCT', 'STOCK', 'CASH', 'EVENT', 'LEVEL', 'DEVICE', 'VALVE', 'PURCHASE')),
    CONSTRAINT ck_audit_log_login_method CHECK (login_method IN ('PIN', 'PASSWORD')),
    CONSTRAINT ck_audit_log_actor_name CHECK (actor_id IS NULL OR actor_name IS NOT NULL)
);
ALTER TABLE audit_log ADD CONSTRAINT fk_audit_log_actor_id FOREIGN KEY (actor_id) REFERENCES member (id);
CREATE INDEX ix_audit_log_created_at ON audit_log (created_at DESC, id DESC);
CREATE INDEX ix_audit_log_actor_id_created_at ON audit_log (actor_id, created_at DESC);
CREATE INDEX ix_audit_log_category_created_at ON audit_log (category, created_at DESC);

COMMIT;
