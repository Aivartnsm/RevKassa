-- Muudatus 2026-12-23 (B51): linnad.
-- - city: linnad, kus ühingul on baar. Esimene linn luuakse siin; nime saab rakenduses muuta.
-- - member.home_city_id: liikme kodulinn, olemasolevad liikmed esimesse linna.
-- - audit_log: uus kategooria CITY.
-- Andmeid ei kao.

BEGIN;

-- Table: city — the places where the organisation has a bar; per-city data refers to it. Never deleted, only deactivated.
CREATE TABLE city (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    name       text        NOT NULL,
    active     boolean     NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT city_pk PRIMARY KEY (id)
);
CREATE UNIQUE INDEX ux_city_name ON city (lower(name));

-- The first city; the admin renames it and adds the others in the app
INSERT INTO city (name) VALUES ('Tallinn');

ALTER TABLE member ADD COLUMN home_city_id bigint;
UPDATE member SET home_city_id = (SELECT min(id) FROM city);
ALTER TABLE member ALTER COLUMN home_city_id SET NOT NULL;
ALTER TABLE member ADD CONSTRAINT fk_member_home_city_id FOREIGN KEY (home_city_id) REFERENCES city (id);
CREATE INDEX ix_member_home_city_id ON member (home_city_id);

ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_category;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_category CHECK (category IN ('AUTH', 'ORGANISATION', 'MEMBER', 'BALANCE',
    'PAYMENT', 'FEE', 'INVOICE', 'PRODUCT', 'STOCK', 'CASH', 'EVENT', 'LEVEL', 'DEVICE', 'VALVE', 'PURCHASE', 'CITY'));

COMMIT;
