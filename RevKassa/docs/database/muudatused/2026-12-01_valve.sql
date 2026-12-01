-- Muudatus 2026-12-01 (B47): valve.
-- - valve_level: tasemed, kelle liikmed näevad valve lehte (adminid alati). Algul Täisliige.
-- - valve_report: valve kanded (märkused, kas loendati õlut ja kassat).
-- Andmeid ei kao.

BEGIN;

-- Table: valve_level — the levels whose members may keep watch (valve); admins always may
CREATE TABLE valve_level (
    level_id bigint NOT NULL,
    CONSTRAINT valve_level_pk PRIMARY KEY (level_id)
);

-- Table: valve_report — what a member on watch left: notes for the next one, and whether they counted the beer and
-- the cash box (the counts themselves are stock_movement STOCKTAKE and cash_movement CORRECTION rows)
CREATE TABLE valve_report (
    id                  bigint      GENERATED ALWAYS AS IDENTITY,
    member_id           bigint      NOT NULL,
    note                text,
    products_counted    integer,
    cash_counted_cents  bigint,
    cash_expected_cents bigint,
    created_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT valve_report_pk PRIMARY KEY (id),
    CONSTRAINT ck_valve_report_products_counted CHECK (products_counted > 0),
    CONSTRAINT ck_valve_report_cash CHECK ((cash_counted_cents IS NULL) = (cash_expected_cents IS NULL)),
    CONSTRAINT ck_valve_report_not_empty CHECK (note IS NOT NULL OR products_counted IS NOT NULL OR cash_counted_cents IS NOT NULL)
);

ALTER TABLE valve_level ADD CONSTRAINT fk_valve_level_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id) ON DELETE CASCADE;
ALTER TABLE valve_report ADD CONSTRAINT fk_valve_report_member_id FOREIGN KEY (member_id) REFERENCES member (id);
CREATE INDEX ix_valve_report_created_at ON valve_report (created_at DESC, id DESC);

-- Full members keep watch from the start
INSERT INTO valve_level (level_id) SELECT id FROM membership_level WHERE name = 'Täisliige';

COMMIT;
