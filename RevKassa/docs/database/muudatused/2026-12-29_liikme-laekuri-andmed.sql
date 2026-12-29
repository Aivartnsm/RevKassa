-- Muudatus 2026-12-29 (B56): liikme laekuri andmed ja tasemete laekuri reeglid.
-- Käivita pärast 2026-12-26_rollid.sql.
-- - member: laekuri veerud; e-post ja PIN võivad puududa (adminil peab e-post olema).
-- - membership_level: pays_dues, repart_percent; lisab puuduvad laekuri tabeli staatused (ksv!, b!vil!, lihtl! ...).
-- Olemasolevate liikmete andmed ja tasemed ei muutu.

BEGIN;

ALTER TABLE member ALTER COLUMN email DROP NOT NULL;
ALTER TABLE member ALTER COLUMN pin_hmac DROP NOT NULL;

ALTER TABLE member
    -- Laekuri andmed (B56). "Perenimi, Eesnimi" nagu registris; null = pole registriga seotud
    ADD COLUMN register_name text,
    ADD COLUMN main_unit text,
    ADD COLUMN convent_city_id bigint,
    ADD COLUMN residence_city_id bigint,
    -- resigned võib olla tõene ka ilma kuupäevata (kuupäev teadmata)
    ADD COLUMN resigned boolean NOT NULL DEFAULT false,
    ADD COLUMN resigned_on date,
    ADD COLUMN deceased boolean NOT NULL DEFAULT false,
    -- viimane päev, mil vabastus kehtib; tähtajatu = 9999-12-31
    ADD COLUMN dues_exempt_until date,
    ADD COLUMN repart_exempt_until date,
    ADD COLUMN treasurer_agreement text,
    ADD COLUMN treasurer_comment text,
    ADD COLUMN disciplined boolean NOT NULL DEFAULT false;

ALTER TABLE member ADD CONSTRAINT ck_member_main_unit CHECK (main_unit IN ('ACTIVE', 'ALUMNI'));
ALTER TABLE member ADD CONSTRAINT ck_member_resigned CHECK (resigned OR resigned_on IS NULL);
ALTER TABLE member ADD CONSTRAINT ck_member_admin_email CHECK (role <> 'ADMIN' OR email IS NOT NULL);
ALTER TABLE member ADD CONSTRAINT fk_member_convent_city_id FOREIGN KEY (convent_city_id) REFERENCES city (id);
ALTER TABLE member ADD CONSTRAINT fk_member_residence_city_id FOREIGN KEY (residence_city_id) REFERENCES city (id);

CREATE INDEX ix_member_convent_city_id ON member (convent_city_id);
CREATE INDEX ix_member_residence_city_id ON member (residence_city_id);
CREATE UNIQUE INDEX ux_member_register_name ON member (lower(register_name));

ALTER TABLE membership_level
    ADD COLUMN pays_dues boolean NOT NULL DEFAULT false,
    ADD COLUMN repart_percent integer;
ALTER TABLE membership_level ADD CONSTRAINT ck_membership_level_repart_percent CHECK (repart_percent BETWEEN 1 AND 100);

-- Uued tasemed nimekirja lõppu; kui sama nimega tase on juba olemas, saab see ainult reeglid
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent)
SELECT v.name, (SELECT coalesce(max(sort_order), 0) FROM membership_level) + v.position, v.pays_dues, v.repart_percent
FROM (VALUES
    (1, 'ksv!', true, 100::integer),
    (2, 'b!vil!', true, 100),
    (3, 'lihtl!', false, 50),
    (4, 'reb!', false, null),
    (5, 'vil!', false, null),
    (6, 'lihtvil!', false, null),
    (7, 'küll!', false, null)
) AS v (position, name, pays_dues, repart_percent)
ON CONFLICT (lower(name)) DO UPDATE SET pays_dues = excluded.pays_dues, repart_percent = excluded.repart_percent;

COMMIT;
