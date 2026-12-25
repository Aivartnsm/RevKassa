-- Muudatus 2026-12-25 (B52b): tooted, ladu ja ostud linna kaupa.
-- - product.city_id: iga linn müüb oma tooteid, olemasolevad esimesse linna. Laoseis käib tootega kaasas.
-- - purchase.city_id: linn, kus ost tehti; olemasolevad esimesse linna.
-- Andmeid ei kao.

BEGIN;

ALTER TABLE product ADD COLUMN city_id bigint;
UPDATE product SET city_id = (SELECT min(id) FROM city);
ALTER TABLE product ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE product ADD CONSTRAINT fk_product_city_id FOREIGN KEY (city_id) REFERENCES city (id);
CREATE INDEX ix_product_city_id ON product (city_id);

ALTER TABLE purchase ADD COLUMN city_id bigint;
UPDATE purchase SET city_id = (SELECT min(id) FROM city);
ALTER TABLE purchase ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE purchase ADD CONSTRAINT fk_purchase_city_id FOREIGN KEY (city_id) REFERENCES city (id);
CREATE INDEX ix_purchase_city_id_created_at ON purchase (city_id, created_at DESC);

COMMIT;
