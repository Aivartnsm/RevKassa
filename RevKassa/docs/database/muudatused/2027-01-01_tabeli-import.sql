-- Muudatus 2027-01-01 (B65): laekuri tabeli import.
-- Käivita pärast 2026-12-30_liikmemaksu-summad.sql ja enne uue versiooni käivitamist.
-- - claim.transaction_type ("Tehinguliik") ja receipt.note (kommentaar): tabeli veerud, mida rakenduses veel polnud.
-- - sheet_import: kes ja millal tabeli importis. Kõige rohkem üks rida, sest imporditakse üks kord.
-- Skript ise ei impordi midagi; olemasolevad nõuded, laekumised ja saldod ei muutu.

BEGIN;

ALTER TABLE claim ADD COLUMN transaction_type text;
ALTER TABLE receipt ADD COLUMN note text;

CREATE TABLE sheet_import (
    id               bigint      GENERATED ALWAYS AS IDENTITY,
    -- SHA-256 failist, hex; faili ennast ei salvestata
    file_hash        text        NOT NULL,
    member_count     int         NOT NULL,
    claim_count      int         NOT NULL,
    receipt_count    int         NOT NULL,
    -- mitu tabeli tulemust erines rakenduse arvutusest
    difference_count int         NOT NULL,
    created_by       bigint      NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT sheet_import_pk PRIMARY KEY (id)
);
ALTER TABLE sheet_import ADD CONSTRAINT fk_sheet_import_created_by FOREIGN KEY (created_by) REFERENCES member (id);
-- Teist rida ei saa lisada
CREATE UNIQUE INDEX ux_sheet_import_once ON sheet_import ((true));

COMMIT;
