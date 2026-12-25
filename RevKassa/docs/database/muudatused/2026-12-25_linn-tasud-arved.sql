-- Muudatus 2026-12-25 (B52d): liikmemaksud, klubitasu ja arved linna kaupa.
-- Käivita pärast 2026-12-25_linn-kassa-maksed-valve.sql.
-- - membership_fee.city_id, club_fee.city_id: senised tasud (ajalooga) jäävad kehtima kõigis olemasolevates linnades.
-- - membership_charge.city_id, invoice.city_id: olemasolevad esimesse linna (seni oli üks IBAN).
-- - Arve number on unikaalne linna piires: igal linnal on oma numeratsioon.
-- Andmeid ei kao.

BEGIN;

ALTER TABLE membership_fee ADD COLUMN city_id bigint;
UPDATE membership_fee SET city_id = (SELECT min(id) FROM city);
ALTER TABLE membership_fee ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE membership_fee ADD CONSTRAINT fk_membership_fee_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ux_membership_fee_level_id_valid_from;
CREATE UNIQUE INDEX ux_membership_fee_city_id_level_id_valid_from ON membership_fee (city_id, level_id, valid_from);
INSERT INTO membership_fee (city_id, level_id, amount_cents, valid_from, created_by, created_at)
SELECT c.id, f.level_id, f.amount_cents, f.valid_from, f.created_by, f.created_at
FROM membership_fee f JOIN city c ON c.id <> f.city_id;

ALTER TABLE club_fee ADD COLUMN city_id bigint;
UPDATE club_fee SET city_id = (SELECT min(id) FROM city);
ALTER TABLE club_fee ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE club_fee ADD CONSTRAINT fk_club_fee_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ux_club_fee_valid_from;
CREATE UNIQUE INDEX ux_club_fee_city_id_valid_from ON club_fee (city_id, valid_from);
INSERT INTO club_fee (city_id, amount_cents, valid_from, created_by, created_at)
SELECT c.id, f.amount_cents, f.valid_from, f.created_by, f.created_at
FROM club_fee f JOIN city c ON c.id <> f.city_id;

ALTER TABLE membership_charge ADD COLUMN city_id bigint;
UPDATE membership_charge SET city_id = (SELECT min(id) FROM city);
ALTER TABLE membership_charge ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE membership_charge ADD CONSTRAINT fk_membership_charge_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ix_membership_charge_month;
CREATE INDEX ix_membership_charge_city_id_month ON membership_charge (city_id, month);

ALTER TABLE invoice ADD COLUMN city_id bigint;
UPDATE invoice SET city_id = (SELECT min(id) FROM city);
ALTER TABLE invoice ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE invoice ADD CONSTRAINT fk_invoice_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ux_invoice_number;
CREATE UNIQUE INDEX ux_invoice_city_id_number ON invoice (city_id, number);
CREATE INDEX ix_invoice_city_id_created_at ON invoice (city_id, created_at DESC);

COMMIT;
