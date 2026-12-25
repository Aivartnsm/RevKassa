-- Muudatus 2026-12-25 (B52c): kassa, maksed ja valve linna kaupa. Käivita pärast 2026-12-25_linn-tooted-ostud.sql.
-- - cash_movement.city_id: igas linnas oma kassa. Müügiread saavad ostu linna, ülejäänud esimese linna.
-- - payment.city_id: linn, kelle kontole maksti; olemasolevad esimesse linna (seni oli üks IBAN).
-- - valve_report.city_id: olemasolevad esimesse linna.
-- - valve_level (city_id, level_id): senised tasemed jäävad kehtima kõigis olemasolevates linnades.
-- Andmeid ei kao.

BEGIN;

ALTER TABLE cash_movement ADD COLUMN city_id bigint;
UPDATE cash_movement SET city_id = coalesce(
    (SELECT p.city_id FROM purchase p WHERE p.id = cash_movement.purchase_id),
    (SELECT min(id) FROM city));
ALTER TABLE cash_movement ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE cash_movement ADD CONSTRAINT fk_cash_movement_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ix_cash_movement_created_at;
CREATE INDEX ix_cash_movement_city_id_created_at ON cash_movement (city_id, created_at DESC, id DESC);

ALTER TABLE payment ADD COLUMN city_id bigint;
UPDATE payment SET city_id = (SELECT min(id) FROM city);
ALTER TABLE payment ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE payment ADD CONSTRAINT fk_payment_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ix_payment_status_reported_at;
CREATE INDEX ix_payment_city_id_status_reported_at ON payment (city_id, status, reported_at);

ALTER TABLE valve_report ADD COLUMN city_id bigint;
UPDATE valve_report SET city_id = (SELECT min(id) FROM city);
ALTER TABLE valve_report ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE valve_report ADD CONSTRAINT fk_valve_report_city_id FOREIGN KEY (city_id) REFERENCES city (id);
DROP INDEX ix_valve_report_created_at;
CREATE INDEX ix_valve_report_city_id_created_at ON valve_report (city_id, created_at DESC, id DESC);

ALTER TABLE valve_level DROP CONSTRAINT valve_level_pk;
ALTER TABLE valve_level ADD COLUMN city_id bigint;
INSERT INTO valve_level (city_id, level_id)
SELECT c.id, v.level_id FROM city c CROSS JOIN valve_level v WHERE v.city_id IS NULL;
DELETE FROM valve_level WHERE city_id IS NULL;
ALTER TABLE valve_level ADD CONSTRAINT valve_level_pk PRIMARY KEY (city_id, level_id);
ALTER TABLE valve_level ADD CONSTRAINT fk_valve_level_city_id FOREIGN KEY (city_id) REFERENCES city (id);

COMMIT;
