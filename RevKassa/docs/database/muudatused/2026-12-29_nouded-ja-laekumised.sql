-- Muudatus 2026-12-29 (B57): nõuded ja laekumised.
-- Käivita pärast 2026-12-29_liikme-laekuri-andmed.sql. Rakendus peab olema peatatud.
-- - uued tabelid claim, receipt, receipt_source; ühine järjekord ledger_position_seq (ka purchase.position).
-- - account_entry: tüübid CLAIM ja RECEIPT, viited claim_id ja receipt_id.
-- - senised maksed, kuutasud, ürituse tasud ja parandused saavad nõueteks ja laekumisteks; saldod ei muutu.

BEGIN;

-- Nõuete, laekumiste ja ostude ühine järjekord (B57): laekumine katab vanima rea enne. Järjekord on lisamise,
-- mitte kuupäeva järgi.
CREATE SEQUENCE ledger_position_seq AS bigint;

-- Table: receipt_source (laekumise allikad; report_group = rühm kuude kokkuvõttes)
CREATE TABLE receipt_source (
    id           bigint  GENERATED ALWAYS AS IDENTITY,
    name         text    NOT NULL,
    report_group text    NOT NULL,
    active       boolean NOT NULL DEFAULT true,
    CONSTRAINT receipt_source_pk PRIMARY KEY (id),
    CONSTRAINT ck_receipt_source_report_group CHECK (report_group IN ('SWED_TARTU', 'SWED_TALLINN', 'OTHER'))
);

-- Table: claim (nõuded: mida liige linnale võlgneb). Jääki, staatust ja tasumise kuupäeva ei salvestata, need arvutatakse.
CREATE TABLE claim (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    member_id    bigint      NOT NULL,
    city_id      bigint      NOT NULL,
    position     bigint      NOT NULL DEFAULT nextval('ledger_position_seq'),
    -- 0 ja negatiivne (parandus) on lubatud
    amount_cents bigint      NOT NULL,
    description  text        NOT NULL,
    claim_date   date        NOT NULL,
    due_date     date        NOT NULL,
    source       text,
    note         text,
    type         text        NOT NULL,
    batch_id     uuid,
    created_by   bigint,
    created_at   timestamptz NOT NULL DEFAULT now(),
    version      bigint      NOT NULL DEFAULT 0,
    deleted_at   timestamptz,
    deleted_by   bigint,
    CONSTRAINT claim_pk PRIMARY KEY (id),
    CONSTRAINT ck_claim_type CHECK (type IN ('MANUAL', 'DUES', 'REPART', 'EVENT', 'IMPORT')),
    CONSTRAINT ck_claim_deleted_by CHECK (deleted_by IS NULL OR deleted_at IS NOT NULL)
);

-- Table: receipt (laekumised: liikme kasuks loetud raha)
CREATE TABLE receipt (
    id               bigint      GENERATED ALWAYS AS IDENTITY,
    -- null = maksja teadmata: ei muuda kellegi saldot
    member_id        bigint,
    city_id          bigint      NOT NULL,
    position         bigint      NOT NULL DEFAULT nextval('ledger_position_seq'),
    -- negatiivne = tagasimakse
    amount_cents     bigint      NOT NULL,
    description      text,
    receipt_date     date        NOT NULL,
    -- tekst, mitte viide: imporditud read jäävad muutmata; rühm leitakse receipt_source nime järgi, muidu OTHER
    source           text,
    transaction_type text,
    created_by       bigint,
    created_at       timestamptz NOT NULL DEFAULT now(),
    version          bigint      NOT NULL DEFAULT 0,
    deleted_at       timestamptz,
    deleted_by       bigint,
    CONSTRAINT receipt_pk PRIMARY KEY (id),
    CONSTRAINT ck_receipt_deleted_by CHECK (deleted_by IS NULL OR deleted_at IS NOT NULL)
);

ALTER TABLE purchase ADD COLUMN position bigint;

ALTER TABLE account_entry
    ADD COLUMN claim_id bigint,
    ADD COLUMN receipt_id bigint;
ALTER TABLE account_entry DROP CONSTRAINT ck_account_entry_type;
ALTER TABLE account_entry ADD CONSTRAINT ck_account_entry_type CHECK (type IN ('PURCHASE', 'PURCHASE_REVERSAL', 'PAYMENT', 'ADJUSTMENT', 'MEMBERSHIP_FEE', 'MEMBERSHIP_FEE_WAIVER', 'EVENT_FEE', 'EVENT_FEE_REVERSAL', 'CLAIM', 'RECEIPT'));

ALTER TABLE claim ADD CONSTRAINT fk_claim_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE claim ADD CONSTRAINT fk_claim_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE claim ADD CONSTRAINT fk_claim_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE claim ADD CONSTRAINT fk_claim_deleted_by FOREIGN KEY (deleted_by) REFERENCES member (id);
ALTER TABLE receipt ADD CONSTRAINT fk_receipt_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE receipt ADD CONSTRAINT fk_receipt_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE receipt ADD CONSTRAINT fk_receipt_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE receipt ADD CONSTRAINT fk_receipt_deleted_by FOREIGN KEY (deleted_by) REFERENCES member (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_claim_id FOREIGN KEY (claim_id) REFERENCES claim (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_receipt_id FOREIGN KEY (receipt_id) REFERENCES receipt (id);

CREATE UNIQUE INDEX ux_claim_position ON claim (position);
CREATE INDEX ix_claim_member_id_city_id_position ON claim (member_id, city_id, position);
CREATE INDEX ix_claim_batch_id ON claim (batch_id);
CREATE UNIQUE INDEX ux_receipt_position ON receipt (position);
CREATE INDEX ix_receipt_member_id_city_id_position ON receipt (member_id, city_id, position);
CREATE UNIQUE INDEX ux_receipt_source_name ON receipt_source (lower(name));
CREATE UNIQUE INDEX ux_purchase_position ON purchase (position);
CREATE INDEX ix_account_entry_claim_id ON account_entry (claim_id);
CREATE INDEX ix_account_entry_receipt_id ON account_entry (receipt_id);
CREATE INDEX ix_account_entry_event_participant_id ON account_entry (event_participant_id);

-- initial data: laekuri tabeli allikad (B57)
INSERT INTO receipt_source (name, report_group) VALUES ('Swed Tartu', 'SWED_TARTU');
INSERT INTO receipt_source (name, report_group) VALUES ('Kuluaruanne Tartu', 'SWED_TARTU');
INSERT INTO receipt_source (name, report_group) VALUES ('Swed Tallinn', 'SWED_TALLINN');
INSERT INTO receipt_source (name, report_group) VALUES ('Sularaha', 'OTHER');
INSERT INTO receipt_source (name, report_group) VALUES ('Kuluaruanne', 'OTHER');
INSERT INTO receipt_source (name, report_group) VALUES ('SEB', 'OTHER');

-- Senised pearaamatu read nõueteks ja laekumisteks, aja järjekorras koos ostudega. Samad reeglid nagu rakenduses
-- (ClaimRecorder): makse ja positiivne parandus → laekumine; tasu ja negatiivne parandus → nõue; tühistus ja tagastus
-- vähendavad sama nõuet, täielikult tagastatud nõue on kustutatud. Pearaamatu summad ja saldod ei muutu.
DO $$
DECLARE
    r         record;
    v_id      bigint;
    v_amount  bigint;
    v_date    date;
BEGIN
    FOR r IN
        SELECT p.created_at, 0 AS kind, p.id, NULL::account_entry AS e FROM purchase p
        UNION ALL
        SELECT e.created_at, 1, e.id, e FROM account_entry e WHERE e.type NOT IN ('PURCHASE', 'PURCHASE_REVERSAL')
        ORDER BY 1, 2, 3
    LOOP
        IF r.kind = 0 THEN
            UPDATE purchase SET position = nextval('ledger_position_seq') WHERE id = r.id;
            CONTINUE;
        END IF;
        v_date := (r.created_at AT TIME ZONE 'Europe/Tallinn')::date;

        IF (r.e).type = 'PAYMENT' OR ((r.e).type = 'ADJUSTMENT' AND (r.e).amount_cents > 0) THEN
            INSERT INTO receipt (member_id, city_id, amount_cents, description, receipt_date, source, created_by, created_at)
            SELECT (r.e).member_id, (r.e).city_id, (r.e).amount_cents,
                   CASE WHEN (r.e).type = 'PAYMENT' THEN (SELECT p.reference FROM payment p WHERE p.id = (r.e).payment_id) ELSE (r.e).note END,
                   v_date,
                   CASE WHEN (r.e).type = 'PAYMENT' THEN 'Swed ' || c.name ELSE 'Parandus' END,
                   (r.e).created_by, r.created_at
            FROM city c WHERE c.id = (r.e).city_id
            RETURNING id INTO v_id;
            UPDATE account_entry SET receipt_id = v_id WHERE id = r.id;
            CONTINUE;
        END IF;

        -- Sama tasu või osaleja kehtiv nõue
        v_id := NULL;
        SELECT c.id, c.amount_cents INTO v_id, v_amount
        FROM claim c JOIN account_entry e ON e.claim_id = c.id
        WHERE c.deleted_at IS NULL
          AND (e.membership_charge_id = (r.e).membership_charge_id OR e.event_participant_id = (r.e).event_participant_id)
        LIMIT 1;

        IF v_id IS NULL THEN
            INSERT INTO claim (member_id, city_id, amount_cents, description, claim_date, due_date, source, type, created_by, created_at)
            VALUES ((r.e).member_id, (r.e).city_id, -(r.e).amount_cents,
                    CASE
                        WHEN (r.e).type = 'ADJUSTMENT' THEN (r.e).note
                        WHEN (r.e).membership_charge_id IS NOT NULL THEN
                            (SELECT CASE WHEN m.club_fee THEN 'Klubitasu' ELSE 'Liikmemaks' END FROM membership_charge m WHERE m.id = (r.e).membership_charge_id)
                        ELSE (SELECT ev.name FROM event_participant ep JOIN event ev ON ev.id = ep.event_id WHERE ep.id = (r.e).event_participant_id)
                    END,
                    v_date, v_date + 21,
                    CASE WHEN (r.e).type = 'ADJUSTMENT' THEN 'Parandus' ELSE 'Lisatud ' || to_char(v_date, 'DD.MM') END,
                    CASE WHEN (r.e).type = 'ADJUSTMENT' THEN 'MANUAL' WHEN (r.e).membership_charge_id IS NOT NULL THEN 'DUES' ELSE 'EVENT' END,
                    (r.e).created_by, r.created_at)
            RETURNING id INTO v_id;
        ELSIF v_amount = (r.e).amount_cents THEN
            UPDATE claim SET deleted_at = r.created_at, deleted_by = (r.e).created_by WHERE id = v_id;
        ELSE
            UPDATE claim SET amount_cents = v_amount - (r.e).amount_cents WHERE id = v_id;
        END IF;
        UPDATE account_entry SET claim_id = v_id WHERE id = r.id;
    END LOOP;

    -- Kontroll: saldo = laekumised − nõuded − ostud; muidu tühistatakse kogu skript
    IF EXISTS (
        SELECT 1
        FROM (
            SELECT member_id, city_id, sum(cents) AS total
            FROM (
                SELECT member_id, city_id, amount_cents AS cents FROM receipt WHERE deleted_at IS NULL AND member_id IS NOT NULL
                UNION ALL SELECT member_id, city_id, -amount_cents FROM claim WHERE deleted_at IS NULL
                UNION ALL SELECT member_id, city_id, -total_cents FROM purchase WHERE status = 'COMPLETED' AND payment_method = 'BALANCE'
            ) row_cents GROUP BY member_id, city_id
        ) t
        FULL JOIN member_balance b USING (member_id, city_id)
        WHERE coalesce(t.total, 0) <> coalesce(b.balance_cents, 0)
    ) THEN
        RAISE EXCEPTION 'Saldo ei võrdu laekumised − nõuded − ostud; midagi ei muudetud';
    END IF;
END $$;

-- Kõik nõuded, laekumised ja parandused on nüüd seotud; ostud ja nende tagastused jäävad ostu külge
ALTER TABLE account_entry ADD CONSTRAINT ck_account_entry_claim_or_receipt CHECK (num_nonnulls(claim_id, receipt_id) = CASE WHEN type IN ('PURCHASE', 'PURCHASE_REVERSAL') THEN 0 ELSE 1 END);
ALTER TABLE purchase ALTER COLUMN position SET DEFAULT nextval('ledger_position_seq');
ALTER TABLE purchase ALTER COLUMN position SET NOT NULL;

COMMIT;
