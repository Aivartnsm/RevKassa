-- Muudatus 2026-12-01 (B43): sularahamakse ostul ja kassa pearaamat.
-- - purchase.payment_method: BALANCE (saldolt, nagu seni) või CASH (sularahas; liikme saldo ei muutu).
--   Olemasolevad ostud on kõik saldoostud: vaikeväärtus BALANCE.
-- - cash_movement: kassa pearaamat (ainult lisatav), jääk = ridade summa. Algab tühjalt (jääk 0 €); kui kastis
--   on juba raha, sisestab admin selle Kassa lehel loendusena.
-- Andmeid ei kao.

BEGIN;

ALTER TABLE purchase ADD COLUMN payment_method text NOT NULL DEFAULT 'BALANCE';
ALTER TABLE purchase ADD CONSTRAINT ck_purchase_payment_method CHECK (payment_method IN ('BALANCE', 'CASH'));

-- The cash box ledger (append only). Balance of the box = sum(amount_cents). A cash sale leaves the member's
-- balance alone and puts the money here instead.
CREATE TABLE cash_movement (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    type         text        NOT NULL,
    amount_cents bigint      NOT NULL,
    purchase_id  bigint,
    note         text,
    created_by   bigint      NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT cash_movement_pk PRIMARY KEY (id),
    CONSTRAINT ck_cash_movement_type CHECK (type IN ('SALE', 'SALE_REVERSAL', 'WITHDRAWAL', 'DEPOSIT', 'CORRECTION')),
    CONSTRAINT ck_cash_movement_amount_sign CHECK (
        (type IN ('SALE', 'DEPOSIT') AND amount_cents > 0)
        OR (type IN ('SALE_REVERSAL', 'WITHDRAWAL') AND amount_cents < 0)
        OR type = 'CORRECTION'),
    CONSTRAINT ck_cash_movement_purchase CHECK ((type IN ('SALE', 'SALE_REVERSAL')) = (purchase_id IS NOT NULL))
);
ALTER TABLE cash_movement ADD CONSTRAINT fk_cash_movement_purchase_id FOREIGN KEY (purchase_id) REFERENCES purchase (id);
ALTER TABLE cash_movement ADD CONSTRAINT fk_cash_movement_created_by FOREIGN KEY (created_by) REFERENCES member (id);
CREATE INDEX ix_cash_movement_created_at ON cash_movement (created_at DESC, id DESC);
CREATE UNIQUE INDEX ux_cash_movement_purchase_id_type ON cash_movement (purchase_id, type) WHERE purchase_id IS NOT NULL;

COMMIT;
