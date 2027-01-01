-- Muudatus 2027-01-01 (B66): paralleelne kasutus laekuri tabeliga.
-- Käivita pärast 2027-01-01_tabeli-import.sql ja enne uue versiooni käivitamist.
-- - sheet_check: iga võrdluse aeg ja erinevuste arvud, et näha, millal numbrid klapivad.
-- - sheet_import.parallel_ended_at, parallel_ended_by: millal ja kes paralleelse kasutuse lõpetas.
-- Olemasolevad andmed ei muutu.

BEGIN;

ALTER TABLE sheet_import ADD COLUMN parallel_ended_at timestamptz;
ALTER TABLE sheet_import ADD COLUMN parallel_ended_by bigint;
ALTER TABLE sheet_import ADD CONSTRAINT ck_sheet_import_parallel_ended CHECK ((parallel_ended_at IS NULL) = (parallel_ended_by IS NULL));
ALTER TABLE sheet_import ADD CONSTRAINT fk_sheet_import_parallel_ended_by FOREIGN KEY (parallel_ended_by) REFERENCES member (id);

CREATE TABLE sheet_check (
    id                  bigint      GENERATED ALWAYS AS IDENTITY,
    -- SHA-256 failist, hex; faili ennast ei salvestata
    file_hash           text        NOT NULL,
    only_in_sheet_count int         NOT NULL,
    only_in_app_count   int         NOT NULL,
    changed_count       int         NOT NULL,
    -- liikmed, kelle ridade järjekord on teine
    order_count         int         NOT NULL,
    balance_count       int         NOT NULL,
    month_count         int         NOT NULL,
    -- "Baar kk-aaaa" read, mille summa pole rakenduse baari kuusumma
    bar_count           int         NOT NULL,
    created_by          bigint      NOT NULL,
    created_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT sheet_check_pk PRIMARY KEY (id)
);
ALTER TABLE sheet_check ADD CONSTRAINT fk_sheet_check_created_by FOREIGN KEY (created_by) REFERENCES member (id);

COMMIT;
