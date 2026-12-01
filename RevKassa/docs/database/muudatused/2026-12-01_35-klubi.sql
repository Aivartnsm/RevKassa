-- Muudatus 2026-12-01 (B45): "35€ klubi".
-- - member.flat_fee_club: liige maksab taseme kuutasu asemel klubitasu ja ürituste osalustasu on talle 0 €.
-- - club_fee: klubitasu alates kuust; algrida 35 € alates 01.01.2026.
-- - membership_charge.club_fee: kas kuutasu oli klubitasu. Olemasolevad read on taseme tasud (false).
-- Andmeid ei kao; ükski liige pole alguses klubis.

BEGIN;

ALTER TABLE member ADD COLUMN flat_fee_club boolean NOT NULL DEFAULT false;
ALTER TABLE membership_charge ADD COLUMN club_fee boolean NOT NULL DEFAULT false;

-- The 35€ club's monthly fee, from a month on; it replaces the level's fee for club members
CREATE TABLE club_fee (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    amount_cents bigint      NOT NULL,
    valid_from   date        NOT NULL,
    created_by   bigint,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT club_fee_pk PRIMARY KEY (id),
    CONSTRAINT ck_club_fee_amount_cents CHECK (amount_cents >= 0),
    CONSTRAINT ck_club_fee_valid_from CHECK (extract(day FROM valid_from) = 1)
);
ALTER TABLE club_fee ADD CONSTRAINT fk_club_fee_created_by FOREIGN KEY (created_by) REFERENCES member (id);
CREATE UNIQUE INDEX ux_club_fee_valid_from ON club_fee (valid_from);
-- The club fee starts at 35 € (created_by null: set with the schema, not by an admin)
INSERT INTO club_fee (amount_cents, valid_from) VALUES (3500, '2026-01-01');

COMMIT;
