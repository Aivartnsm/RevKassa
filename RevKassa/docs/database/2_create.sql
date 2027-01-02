-- RevKassa skeem (PostgreSQL 16). Kavand: docs/DB-MODEL.md
-- Loob kogu praeguse skeemi nullist + esimese linna ja viis algset liikmetaset.
-- Konventsioonid: id bigint identity, raha *_cents bigint, ajatemplid timestamptz,
-- enumid text + check, FK fk_<tabel>_<veerg>, indeksid ix_/ux_<tabel>_<veerud>.

-- tables
-- Table: city — the places where the organisation has a bar; per-city data refers to it. Never deleted, only deactivated.
CREATE TABLE city (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    name       text        NOT NULL,
    active     boolean     NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT city_pk PRIMARY KEY (id)
);

-- Table: membership_level
CREATE TABLE membership_level (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    name       text        NOT NULL,
    sort_order integer     NOT NULL,
    active     boolean     NOT NULL DEFAULT true,
    -- Laekuri reeglid (B56): kas maksab liikmemaksu; osa repardist protsentides, null = pole repartide nimekirjas
    pays_dues      boolean NOT NULL DEFAULT false,
    repart_percent integer,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT membership_level_pk PRIMARY KEY (id),
    CONSTRAINT ck_membership_level_repart_percent CHECK (repart_percent BETWEEN 1 AND 100)
);

-- Table: member
CREATE TABLE member (
    id             bigint      GENERATED ALWAYS AS IDENTITY,
    -- E-post ja PIN võivad puududa: selline liige ei saa sisse logida ega kirju (B56)
    email          text,
    display_name   text        NOT NULL,
    pin_hmac       text,
    password_hash  text,
    role           text        NOT NULL,
    active         boolean     NOT NULL DEFAULT true,
    fee_exempt     boolean     NOT NULL DEFAULT false,
    flat_fee_club  boolean     NOT NULL DEFAULT false,
    level_id       bigint      NOT NULL,
    home_city_id   bigint      NOT NULL,
    -- Laekuri andmed (B56). "Perenimi, Eesnimi" nagu registris; null = pole registriga seotud
    register_name       text,
    main_unit           text,
    convent_city_id     bigint,
    residence_city_id   bigint,
    -- resigned võib olla tõene ka ilma kuupäevata (kuupäev teadmata)
    resigned            boolean     NOT NULL DEFAULT false,
    resigned_on         date,
    deceased            boolean     NOT NULL DEFAULT false,
    -- viimane päev, mil vabastus kehtib; tähtajatu = 9999-12-31
    dues_exempt_until   date,
    repart_exempt_until date,
    treasurer_agreement text,
    treasurer_comment   text,
    disciplined         boolean     NOT NULL DEFAULT false,
    pin_changed_at timestamptz,
    created_at     timestamptz NOT NULL DEFAULT now(),
    version        bigint      NOT NULL DEFAULT 0,
    CONSTRAINT member_pk PRIMARY KEY (id),
    CONSTRAINT ck_member_role CHECK (role IN ('MEMBER', 'ADMIN')),
    CONSTRAINT ck_member_main_unit CHECK (main_unit IN ('ACTIVE', 'ALUMNI')),
    CONSTRAINT ck_member_resigned CHECK (resigned OR resigned_on IS NULL),
    -- E-postita liige ei saa sisse logida, admin peab saama
    CONSTRAINT ck_member_admin_email CHECK (role <> 'ADMIN' OR email IS NOT NULL)
);

-- Table: member_balance (liikme saldo linna kaupa; vahemälu account_entry ridade summast, rea puudumine = 0)
CREATE TABLE member_balance (
    member_id     bigint NOT NULL,
    city_id       bigint NOT NULL,
    balance_cents bigint NOT NULL,
    CONSTRAINT member_balance_pk PRIMARY KEY (member_id, city_id)
);

-- Table: product
CREATE TABLE product (
    id                  bigint      GENERATED ALWAYS AS IDENTITY,
    -- Every city has its own products and stock (B52b)
    city_id             bigint      NOT NULL,
    name                text        NOT NULL,
    style               text,
    volume_ml           integer,
    price_cents         bigint      NOT NULL,
    cost_cents          bigint,
    stock_qty           integer     NOT NULL DEFAULT 0,
    low_stock_threshold integer     NOT NULL DEFAULT 6,
    sort_order          integer     NOT NULL DEFAULT 0,
    active              boolean     NOT NULL DEFAULT true,
    image_version       integer,
    -- How the buy view draws the product while it has no picture (B48)
    shape               text        NOT NULL DEFAULT 'BOTTLE',
    label_color         text,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    version             bigint      NOT NULL DEFAULT 0,
    CONSTRAINT product_pk PRIMARY KEY (id),
    CONSTRAINT ck_product_price_cents CHECK (price_cents > 0),
    CONSTRAINT ck_product_cost_cents CHECK (cost_cents >= 0),
    CONSTRAINT ck_product_shape CHECK (shape IN ('BOTTLE', 'CAN')),
    CONSTRAINT ck_product_label_color CHECK (label_color ~ '^#[0-9A-F]{6}$')
);

-- Nõuete, laekumiste ja ostude ühine järjekord (B57): laekumine katab vanima rea enne. Järjekord on lisamise,
-- mitte kuupäeva järgi.
CREATE SEQUENCE ledger_position_seq AS bigint;

-- Table: purchase
-- The product's picture for the buy view, already shrunk by the server. Kept in the database so the backup has it.
CREATE TABLE product_image (
    product_id   bigint      NOT NULL,
    content_type text        NOT NULL,
    image_data   bytea       NOT NULL,
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT product_image_pk PRIMARY KEY (product_id),
    CONSTRAINT ck_product_image_content_type CHECK (content_type IN ('image/jpeg', 'image/png'))
);

CREATE TABLE purchase (
    id             bigint      GENERATED ALWAYS AS IDENTITY,
    member_id      bigint      NOT NULL,
    city_id        bigint      NOT NULL,
    total_cents    bigint      NOT NULL,
    status         text        NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    reversed_at    timestamptz,
    reversed_by    bigint,
    request_id     uuid,
    payment_method text        NOT NULL DEFAULT 'BALANCE',
    position       bigint      NOT NULL DEFAULT nextval('ledger_position_seq'),
    CONSTRAINT purchase_pk PRIMARY KEY (id),
    CONSTRAINT ck_purchase_total_cents CHECK (total_cents > 0),
    CONSTRAINT ck_purchase_status CHECK (status IN ('COMPLETED', 'REVERSED')),
    CONSTRAINT ck_purchase_payment_method CHECK (payment_method IN ('BALANCE', 'CASH'))
);

-- Table: purchase_line
CREATE TABLE purchase_line (
    id               bigint  GENERATED ALWAYS AS IDENTITY,
    purchase_id      bigint  NOT NULL,
    product_id       bigint  NOT NULL,
    quantity         integer NOT NULL,
    unit_price_cents bigint  NOT NULL,
    unit_cost_cents  bigint,
    CONSTRAINT purchase_line_pk PRIMARY KEY (id),
    CONSTRAINT ck_purchase_line_quantity CHECK (quantity > 0),
    CONSTRAINT ck_purchase_line_unit_cost_cents CHECK (unit_cost_cents >= 0)
);

-- Table: payment
CREATE TABLE payment (
    id            bigint      GENERATED ALWAYS AS IDENTITY,
    member_id     bigint      NOT NULL,
    -- Whose bank account it was paid to (B52c)
    city_id       bigint      NOT NULL,
    amount_cents  bigint      NOT NULL,
    method        text        NOT NULL,
    reference     text,
    status        text        NOT NULL,
    reported_at   timestamptz NOT NULL DEFAULT now(),
    decided_by    bigint,
    decided_at    timestamptz,
    decision_note text,
    CONSTRAINT payment_pk PRIMARY KEY (id),
    CONSTRAINT ck_payment_amount_cents CHECK (amount_cents > 0),
    CONSTRAINT ck_payment_method CHECK (method IN ('BANK_TRANSFER')),
    CONSTRAINT ck_payment_status CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED'))
);

-- Table: member_favourite
CREATE TABLE member_favourite (
    member_id  bigint      NOT NULL,
    product_id bigint      NOT NULL,
    position   integer     NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT member_favourite_pk PRIMARY KEY (member_id, product_id)
);

-- Table: membership_fee
-- Ajalugu: kuni B61-ni võttis rakendus kuutasu ise; membership_fee, club_fee ja member.fee_exempt ei mõjuta enam midagi
CREATE TABLE membership_fee (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    -- Every city sets its own fees (B52d)
    city_id      bigint      NOT NULL,
    level_id     bigint      NOT NULL,
    amount_cents bigint      NOT NULL,
    valid_from   date        NOT NULL,
    created_by   bigint      NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT membership_fee_pk PRIMARY KEY (id),
    CONSTRAINT ck_membership_fee_amount_cents CHECK (amount_cents >= 0),
    CONSTRAINT ck_membership_fee_valid_from CHECK (extract(day FROM valid_from) = 1)
);

-- Table: membership_charge
-- The 35€ club's monthly fee, from a month on; it replaces the level's fee for club members
CREATE TABLE club_fee (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    city_id      bigint      NOT NULL,
    amount_cents bigint      NOT NULL,
    valid_from   date        NOT NULL,
    created_by   bigint,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT club_fee_pk PRIMARY KEY (id),
    CONSTRAINT ck_club_fee_amount_cents CHECK (amount_cents >= 0),
    CONSTRAINT ck_club_fee_valid_from CHECK (extract(day FROM valid_from) = 1)
);

CREATE TABLE membership_charge (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    member_id    bigint      NOT NULL,
    -- The member's home city when charged
    city_id      bigint      NOT NULL,
    month        date        NOT NULL,
    level_id     bigint      NOT NULL,
    amount_cents bigint      NOT NULL,
    status       text        NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    waived_by    bigint,
    waived_at    timestamptz,
    waive_note   text,
    club_fee     boolean     NOT NULL DEFAULT false,
    CONSTRAINT membership_charge_pk PRIMARY KEY (id),
    CONSTRAINT ck_membership_charge_amount_cents CHECK (amount_cents > 0),
    CONSTRAINT ck_membership_charge_month CHECK (extract(day FROM month) = 1),
    CONSTRAINT ck_membership_charge_status CHECK (status IN ('CHARGED', 'WAIVED')),
    CONSTRAINT ck_membership_charge_waive_note CHECK (status <> 'WAIVED' OR waive_note IS NOT NULL)
);

-- Table: invoice
CREATE TABLE invoice (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    -- Whose IBAN is on it; numbered per city
    city_id      bigint      NOT NULL,
    number       text        NOT NULL,
    member_id    bigint      NOT NULL,
    email_to     text        NOT NULL,
    amount_cents bigint      NOT NULL,
    due_date     date        NOT NULL,
    status       text        NOT NULL,
    error        text,
    sent_by      bigint      NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    sent_at      timestamptz,
    CONSTRAINT invoice_pk PRIMARY KEY (id),
    CONSTRAINT ck_invoice_amount_cents CHECK (amount_cents > 0),
    CONSTRAINT ck_invoice_status CHECK (status IN ('SENT', 'FAILED'))
);

-- Table: trusted_device (admini registreeritud seade, kus PIN-iga sisselogimine on lubatud)
CREATE TABLE trusted_device (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    name         text        NOT NULL,
    token_hash   text        NOT NULL,
    created_by   bigint      NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    last_used_at timestamptz,
    revoked_by   bigint,
    revoked_at   timestamptz,
    city_id      bigint      NOT NULL,
    CONSTRAINT trusted_device_pk PRIMARY KEY (id)
);

-- Table: password_token (ühekordne parooli määramise link: kutse või lähtestamine)
CREATE TABLE password_token (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    member_id  bigint      NOT NULL,
    token_hash text        NOT NULL,
    purpose    text        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_by bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT password_token_pk PRIMARY KEY (id),
    CONSTRAINT ck_password_token_purpose CHECK (purpose IN ('INVITE', 'RESET'))
);

-- Table: organisation (üks rida linna kohta: saaja nimi ja IBAN pangaülekannete ja arvete jaoks; admin muudab)
CREATE TABLE organisation (
    id         integer     GENERATED BY DEFAULT AS IDENTITY,
    city_id    bigint      NOT NULL,
    name       text,
    iban       text,
    updated_by bigint,
    updated_at timestamptz,
    version    bigint      NOT NULL DEFAULT 0,
    dues_cents      bigint NOT NULL DEFAULT 1500,
    club_dues_cents bigint NOT NULL DEFAULT 3000,
    CONSTRAINT organisation_pk PRIMARY KEY (id),
    CONSTRAINT ck_organisation_dues_cents CHECK (dues_cents > 0),
    CONSTRAINT ck_organisation_club_dues_cents CHECK (club_dues_cents > 0)
);

-- Table: event
CREATE TABLE event (
    id          bigint      GENERATED ALWAYS AS IDENTITY,
    city_id     bigint      NOT NULL,
    name        text        NOT NULL,
    starts_at   timestamptz NOT NULL,
    location    text,
    description text,
    status      text        NOT NULL,
    signup_open boolean     NOT NULL DEFAULT false,
    created_by  bigint      NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    version     bigint      NOT NULL DEFAULT 0,
    CONSTRAINT event_pk PRIMARY KEY (id),
    CONSTRAINT ck_event_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'CANCELLED')),
    -- Members can sign up only to a published event
    CONSTRAINT ck_event_signup_open CHECK (NOT signup_open OR status = 'PUBLISHED')
);

-- Table: event_level_fee (one level's fee in one price period; valid_from null = from the start)
CREATE TABLE event_level_fee (
    id           bigint GENERATED ALWAYS AS IDENTITY,
    event_id     bigint NOT NULL,
    level_id     bigint NOT NULL,
    valid_from   date,
    amount_cents bigint NOT NULL,
    CONSTRAINT event_level_fee_pk PRIMARY KEY (id),
    CONSTRAINT ck_event_level_fee_amount_cents CHECK (amount_cents >= 0)
);

-- Table: event_participant
-- Levels whose members must take part: they are added as participants when the event is published
CREATE TABLE event_mandatory_level (
    id       bigint GENERATED ALWAYS AS IDENTITY,
    event_id bigint NOT NULL,
    level_id bigint NOT NULL,
    CONSTRAINT event_mandatory_level_pk PRIMARY KEY (id)
);

CREATE TABLE event_participant (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    event_id   bigint      NOT NULL,
    member_id  bigint      NOT NULL,
    level_id   bigint      NOT NULL,
    fee_cents  bigint      NOT NULL,
    status     text        NOT NULL,
    added_by   bigint      NOT NULL,
    added_at   timestamptz NOT NULL DEFAULT now(),
    removed_at timestamptz,
    charged_at timestamptz,
    claim_id   bigint,
    CONSTRAINT event_participant_pk PRIMARY KEY (id),
    CONSTRAINT ck_event_participant_fee_cents CHECK (fee_cents >= 0),
    CONSTRAINT ck_event_participant_status CHECK (status IN ('ACTIVE', 'REMOVED'))
);

-- Table: event_budget_line
CREATE TABLE event_budget_line (
    id            bigint      GENERATED ALWAYS AS IDENTITY,
    event_id      bigint      NOT NULL,
    category      text        NOT NULL,
    description   text        NOT NULL,
    planned_cents bigint      NOT NULL,
    actual_cents  bigint,
    note          text,
    source        text        NOT NULL DEFAULT 'MANUAL',
    sort_order    integer     NOT NULL DEFAULT 0,
    created_by    bigint      NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT event_budget_line_pk PRIMARY KEY (id),
    CONSTRAINT ck_event_budget_line_category CHECK (category IN ('DRINKS', 'SNACKS', 'FOOD', 'ENTERTAINMENT', 'VENUE', 'DECORATION', 'OTHER')),
    CONSTRAINT ck_event_budget_line_planned_cents CHECK (planned_cents >= 0),
    CONSTRAINT ck_event_budget_line_actual_cents CHECK (actual_cents >= 0),
    CONSTRAINT ck_event_budget_line_source CHECK (source IN ('MANUAL', 'AI'))
);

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
    -- "Tehinguliik"; imporditud nõuetel kuu (B65)
    transaction_type text,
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
    note             text,
    created_by       bigint,
    created_at       timestamptz NOT NULL DEFAULT now(),
    version          bigint      NOT NULL DEFAULT 0,
    deleted_at       timestamptz,
    deleted_by       bigint,
    CONSTRAINT receipt_pk PRIMARY KEY (id),
    CONSTRAINT ck_receipt_deleted_by CHECK (deleted_by IS NULL OR deleted_at IS NOT NULL)
);

-- Table: account_entry (rahapearaamat, ainult lisatav)
CREATE TABLE account_entry (
    id                   bigint      GENERATED ALWAYS AS IDENTITY,
    member_id            bigint      NOT NULL,
    city_id              bigint      NOT NULL,
    type                 text        NOT NULL,
    amount_cents         bigint      NOT NULL,
    purchase_id          bigint,
    payment_id           bigint,
    membership_charge_id bigint,
    event_participant_id bigint,
    note                 text,
    created_by           bigint,
    created_at           timestamptz NOT NULL DEFAULT now(),
    claim_id             bigint,
    receipt_id           bigint,
    CONSTRAINT account_entry_pk PRIMARY KEY (id),
    CONSTRAINT ck_account_entry_type CHECK (type IN ('PURCHASE', 'PURCHASE_REVERSAL', 'PAYMENT', 'ADJUSTMENT', 'MEMBERSHIP_FEE', 'MEMBERSHIP_FEE_WAIVER', 'EVENT_FEE', 'EVENT_FEE_REVERSAL', 'CLAIM', 'RECEIPT')),
    CONSTRAINT ck_account_entry_amount_cents CHECK (amount_cents <> 0),
    CONSTRAINT ck_account_entry_note CHECK (type NOT IN ('ADJUSTMENT', 'MEMBERSHIP_FEE_WAIVER') OR note IS NOT NULL),
    -- iga rida peale ostude kuulub ühe nõude või laekumise juurde (B57)
    CONSTRAINT ck_account_entry_claim_or_receipt CHECK (num_nonnulls(claim_id, receipt_id) = CASE WHEN type IN ('PURCHASE', 'PURCHASE_REVERSAL') THEN 0 ELSE 1 END)
);

-- Table: sheet_import (laekuri tabeli import, B65: kõige rohkem üks rida, sest imporditakse üks kord)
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
    -- paralleelne kasutus tabeliga on lõpetatud (B66)
    parallel_ended_at timestamptz,
    parallel_ended_by bigint,
    CONSTRAINT sheet_import_pk PRIMARY KEY (id),
    CONSTRAINT ck_sheet_import_parallel_ended CHECK ((parallel_ended_at IS NULL) = (parallel_ended_by IS NULL))
);

-- Table: sheet_check (võrdlused laekuri tabeliga paralleelse kasutuse ajal, B66)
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

-- Table: audit_log (tegevuste logi, ainult lisatav). Who did what with what; written in the same transaction as the
-- change (logins in their own). actor null = the system (e.g. the monthly fee job) or an unknown person (failed login).
-- The names are copied, so the log keeps reading the same after a rename.
CREATE TABLE audit_log (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    created_at   timestamptz NOT NULL DEFAULT now(),
    actor_id     bigint,
    actor_name   text,
    login_method text,
    category     text        NOT NULL,
    action       text        NOT NULL,
    target_type  text,
    target_id    bigint,
    target_name  text,
    details      text,
    city_id      bigint,
    CONSTRAINT audit_log_pk PRIMARY KEY (id),
    CONSTRAINT ck_audit_log_category CHECK (category IN ('AUTH', 'ORGANISATION', 'MEMBER', 'BALANCE', 'PAYMENT', 'FEE',
        'INVOICE', 'PRODUCT', 'STOCK', 'CASH', 'EVENT', 'LEVEL', 'DEVICE', 'VALVE', 'PURCHASE', 'CITY', 'ROLE',
        'CLAIM', 'RECEIPT')),
    CONSTRAINT ck_audit_log_login_method CHECK (login_method IN ('PIN', 'PASSWORD')),
    CONSTRAINT ck_audit_log_actor_name CHECK (actor_id IS NULL OR actor_name IS NOT NULL)
);

-- Table: role — admin rights an admin puts together and gives to members (B54); member.role stays the built-in one
CREATE TABLE role (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    name       text        NOT NULL,
    -- null = every city
    city_id    bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL DEFAULT 0,
    CONSTRAINT role_pk PRIMARY KEY (id)
);

-- Table: role_permission — the admin pages a role opens; EDIT includes VIEW, a missing page is closed
CREATE TABLE role_permission (
    role_id bigint NOT NULL,
    page    text   NOT NULL,
    level   text   NOT NULL,
    CONSTRAINT role_permission_pk PRIMARY KEY (role_id, page),
    CONSTRAINT ck_role_permission_page CHECK (page IN ('DASHBOARD', 'PAYMENTS', 'CASH', 'INVOICES', 'FEES', 'CLAIMS',
        'RECEIPTS', 'DEBTS', 'MONTHLY_INCOME', 'REPORTS', 'PRODUCTS', 'DELIVERY', 'STOCKTAKE', 'VALVE', 'IMAGE_LIBRARY', 'EVENTS', 'MEMBERS', 'LOGS', 'DEVICES')),
    CONSTRAINT ck_role_permission_level CHECK (level IN ('VIEW', 'EDIT'))
);

-- Table: member_role — a member may have several roles, their rights add up
CREATE TABLE member_role (
    member_id bigint NOT NULL,
    role_id   bigint NOT NULL,
    CONSTRAINT member_role_pk PRIMARY KEY (member_id, role_id)
);

-- Table: valve_level — the levels whose members may keep watch (valve) in a city; admins always may
CREATE TABLE valve_level (
    city_id  bigint NOT NULL,
    level_id bigint NOT NULL,
    CONSTRAINT valve_level_pk PRIMARY KEY (city_id, level_id)
);

-- Table: valve_report — what a member on watch left: notes for the next one, and whether they counted the beer and
-- the cash box (the corrections are stock_movement STOCKTAKE and cash_movement CORRECTION rows)
CREATE TABLE valve_report (
    id                  bigint      GENERATED ALWAYS AS IDENTITY,
    member_id           bigint      NOT NULL,
    city_id             bigint      NOT NULL,
    note                text,
    products_counted    integer,
    cash_counted_cents  bigint,
    cash_expected_cents bigint,
    created_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT valve_report_pk PRIMARY KEY (id),
    CONSTRAINT ck_valve_report_products_counted CHECK (products_counted > 0),
    CONSTRAINT ck_valve_report_cash CHECK ((cash_counted_cents IS NULL) = (cash_expected_cents IS NULL)),
    CONSTRAINT ck_valve_report_not_empty CHECK (note IS NOT NULL OR products_counted IS NOT NULL OR cash_counted_cents IS NOT NULL)
);

-- Table: valve_report_line — the beer count of a valve report as it was that day, one row per product on the valve page;
-- counted_qty null = not counted. Never changed: product_name and expected_qty are copies (B67)
CREATE TABLE valve_report_line (
    id              bigint  GENERATED ALWAYS AS IDENTITY,
    valve_report_id bigint  NOT NULL,
    position        integer NOT NULL,
    product_id      bigint  NOT NULL,
    product_name    text    NOT NULL,
    expected_qty    integer NOT NULL,
    counted_qty     integer,
    CONSTRAINT valve_report_line_pk PRIMARY KEY (id),
    CONSTRAINT ck_valve_report_line_counted_qty CHECK (counted_qty >= 0)
);

-- Table: image_library — cut-out product pictures the admin picks from (B50); copied to a product when chosen
CREATE TABLE image_library (
    id                     bigint      GENERATED ALWAYS AS IDENTITY,
    name                   text        NOT NULL,
    search_name            text        NOT NULL,
    content_type           text        NOT NULL,
    image_data             bytea       NOT NULL,
    thumbnail_data         bytea       NOT NULL,
    created_by             bigint      NOT NULL,
    created_at             timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT image_library_pk PRIMARY KEY (id),
    CONSTRAINT ck_image_library_content_type CHECK (content_type IN ('image/png', 'image/jpeg'))
);

-- Table: stock_movement (laopearaamat, ainult lisatav)
-- The cash box ledger (append only). Balance of the box = sum(amount_cents). A cash sale leaves the member's
-- balance alone and puts the money here instead.
CREATE TABLE cash_movement (
    id           bigint      GENERATED ALWAYS AS IDENTITY,
    -- Every city has its own cash box (B52c)
    city_id      bigint      NOT NULL,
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

CREATE TABLE stock_movement (
    id              bigint      GENERATED ALWAYS AS IDENTITY,
    product_id      bigint      NOT NULL,
    type            text        NOT NULL,
    quantity_delta  integer     NOT NULL,
    unit_cost_cents bigint,
    purchase_id     bigint,
    note            text,
    created_by      bigint      NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT stock_movement_pk PRIMARY KEY (id),
    CONSTRAINT ck_stock_movement_type CHECK (type IN ('DELIVERY', 'SALE', 'SALE_REVERSAL', 'STOCKTAKE', 'WRITE_OFF')),
    CONSTRAINT ck_stock_movement_quantity_delta CHECK (quantity_delta <> 0)
);

-- foreign keys
ALTER TABLE member ADD CONSTRAINT fk_member_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);
ALTER TABLE member ADD CONSTRAINT fk_member_home_city_id FOREIGN KEY (home_city_id) REFERENCES city (id);
ALTER TABLE member ADD CONSTRAINT fk_member_convent_city_id FOREIGN KEY (convent_city_id) REFERENCES city (id);
ALTER TABLE member ADD CONSTRAINT fk_member_residence_city_id FOREIGN KEY (residence_city_id) REFERENCES city (id);

ALTER TABLE product ADD CONSTRAINT fk_product_city_id FOREIGN KEY (city_id) REFERENCES city (id);

ALTER TABLE purchase ADD CONSTRAINT fk_purchase_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE purchase ADD CONSTRAINT fk_purchase_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE purchase ADD CONSTRAINT fk_purchase_reversed_by FOREIGN KEY (reversed_by) REFERENCES member (id);

ALTER TABLE purchase_line ADD CONSTRAINT fk_purchase_line_purchase_id FOREIGN KEY (purchase_id) REFERENCES purchase (id);
ALTER TABLE product_image ADD CONSTRAINT fk_product_image_product_id FOREIGN KEY (product_id) REFERENCES product (id);
ALTER TABLE purchase_line ADD CONSTRAINT fk_purchase_line_product_id FOREIGN KEY (product_id) REFERENCES product (id);

ALTER TABLE payment ADD CONSTRAINT fk_payment_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE payment ADD CONSTRAINT fk_payment_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE payment ADD CONSTRAINT fk_payment_decided_by FOREIGN KEY (decided_by) REFERENCES member (id);

-- lemmikud on eelistus, mitte pearaamat: liikme kustutamine kustutab ka need
ALTER TABLE member_favourite ADD CONSTRAINT fk_member_favourite_member_id FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE;
ALTER TABLE member_favourite ADD CONSTRAINT fk_member_favourite_product_id FOREIGN KEY (product_id) REFERENCES product (id);

ALTER TABLE club_fee ADD CONSTRAINT fk_club_fee_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE club_fee ADD CONSTRAINT fk_club_fee_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE membership_fee ADD CONSTRAINT fk_membership_fee_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE membership_fee ADD CONSTRAINT fk_membership_fee_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);
ALTER TABLE membership_fee ADD CONSTRAINT fk_membership_fee_created_by FOREIGN KEY (created_by) REFERENCES member (id);

ALTER TABLE membership_charge ADD CONSTRAINT fk_membership_charge_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE membership_charge ADD CONSTRAINT fk_membership_charge_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE membership_charge ADD CONSTRAINT fk_membership_charge_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);
ALTER TABLE membership_charge ADD CONSTRAINT fk_membership_charge_waived_by FOREIGN KEY (waived_by) REFERENCES member (id);

ALTER TABLE invoice ADD CONSTRAINT fk_invoice_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE invoice ADD CONSTRAINT fk_invoice_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE invoice ADD CONSTRAINT fk_invoice_sent_by FOREIGN KEY (sent_by) REFERENCES member (id);

ALTER TABLE trusted_device ADD CONSTRAINT fk_trusted_device_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE trusted_device ADD CONSTRAINT fk_trusted_device_revoked_by FOREIGN KEY (revoked_by) REFERENCES member (id);
ALTER TABLE trusted_device ADD CONSTRAINT fk_trusted_device_city_id FOREIGN KEY (city_id) REFERENCES city (id);

ALTER TABLE password_token ADD CONSTRAINT fk_password_token_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE password_token ADD CONSTRAINT fk_password_token_created_by FOREIGN KEY (created_by) REFERENCES member (id);

ALTER TABLE organisation ADD CONSTRAINT fk_organisation_updated_by FOREIGN KEY (updated_by) REFERENCES member (id);
ALTER TABLE organisation ADD CONSTRAINT fk_organisation_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE audit_log ADD CONSTRAINT fk_audit_log_city_id FOREIGN KEY (city_id) REFERENCES city (id);

ALTER TABLE event ADD CONSTRAINT fk_event_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE event ADD CONSTRAINT fk_event_created_by FOREIGN KEY (created_by) REFERENCES member (id);

ALTER TABLE event_level_fee ADD CONSTRAINT fk_event_level_fee_event_id FOREIGN KEY (event_id) REFERENCES event (id) ON DELETE CASCADE;
ALTER TABLE event_level_fee ADD CONSTRAINT fk_event_level_fee_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);

ALTER TABLE event_mandatory_level ADD CONSTRAINT fk_event_mandatory_level_event_id FOREIGN KEY (event_id) REFERENCES event (id);
ALTER TABLE event_mandatory_level ADD CONSTRAINT fk_event_mandatory_level_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);
ALTER TABLE event_participant ADD CONSTRAINT fk_event_participant_event_id FOREIGN KEY (event_id) REFERENCES event (id);
ALTER TABLE event_participant ADD CONSTRAINT fk_event_participant_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE event_participant ADD CONSTRAINT fk_event_participant_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);
ALTER TABLE event_participant ADD CONSTRAINT fk_event_participant_added_by FOREIGN KEY (added_by) REFERENCES member (id);
ALTER TABLE event_participant ADD CONSTRAINT fk_event_participant_claim_id FOREIGN KEY (claim_id) REFERENCES claim (id);

-- eelarveread on planeerimisandmed, mitte pearaamat
ALTER TABLE event_budget_line ADD CONSTRAINT fk_event_budget_line_event_id FOREIGN KEY (event_id) REFERENCES event (id) ON DELETE CASCADE;
ALTER TABLE event_budget_line ADD CONSTRAINT fk_event_budget_line_created_by FOREIGN KEY (created_by) REFERENCES member (id);

-- Vahemälu läheb liikmega kaasa; pearaamatu read (ilma CASCADE'ita) ei lase kontoajalooga liiget kustutada
ALTER TABLE member_balance ADD CONSTRAINT fk_member_balance_member_id FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE;
ALTER TABLE member_balance ADD CONSTRAINT fk_member_balance_city_id FOREIGN KEY (city_id) REFERENCES city (id);

ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_purchase_id FOREIGN KEY (purchase_id) REFERENCES purchase (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_payment_id FOREIGN KEY (payment_id) REFERENCES payment (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_membership_charge_id FOREIGN KEY (membership_charge_id) REFERENCES membership_charge (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_event_participant_id FOREIGN KEY (event_participant_id) REFERENCES event_participant (id);
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_created_by FOREIGN KEY (created_by) REFERENCES member (id);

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
ALTER TABLE sheet_import ADD CONSTRAINT fk_sheet_import_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE sheet_import ADD CONSTRAINT fk_sheet_import_parallel_ended_by FOREIGN KEY (parallel_ended_by) REFERENCES member (id);
ALTER TABLE sheet_check ADD CONSTRAINT fk_sheet_check_created_by FOREIGN KEY (created_by) REFERENCES member (id);

ALTER TABLE cash_movement ADD CONSTRAINT fk_cash_movement_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE cash_movement ADD CONSTRAINT fk_cash_movement_purchase_id FOREIGN KEY (purchase_id) REFERENCES purchase (id);
ALTER TABLE cash_movement ADD CONSTRAINT fk_cash_movement_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE stock_movement ADD CONSTRAINT fk_stock_movement_product_id FOREIGN KEY (product_id) REFERENCES product (id);
ALTER TABLE stock_movement ADD CONSTRAINT fk_stock_movement_purchase_id FOREIGN KEY (purchase_id) REFERENCES purchase (id);
ALTER TABLE stock_movement ADD CONSTRAINT fk_stock_movement_created_by FOREIGN KEY (created_by) REFERENCES member (id);
ALTER TABLE audit_log ADD CONSTRAINT fk_audit_log_actor_id FOREIGN KEY (actor_id) REFERENCES member (id);
ALTER TABLE valve_level ADD CONSTRAINT fk_valve_level_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE valve_level ADD CONSTRAINT fk_valve_level_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id) ON DELETE CASCADE;
ALTER TABLE role ADD CONSTRAINT fk_role_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE role_permission ADD CONSTRAINT fk_role_permission_role_id FOREIGN KEY (role_id) REFERENCES role (id) ON DELETE CASCADE;
ALTER TABLE member_role ADD CONSTRAINT fk_member_role_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE member_role ADD CONSTRAINT fk_member_role_role_id FOREIGN KEY (role_id) REFERENCES role (id) ON DELETE CASCADE;
ALTER TABLE valve_report ADD CONSTRAINT fk_valve_report_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE valve_report ADD CONSTRAINT fk_valve_report_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE valve_report_line ADD CONSTRAINT fk_valve_report_line_valve_report_id FOREIGN KEY (valve_report_id) REFERENCES valve_report (id);
ALTER TABLE valve_report_line ADD CONSTRAINT fk_valve_report_line_product_id FOREIGN KEY (product_id) REFERENCES product (id);
ALTER TABLE image_library ADD CONSTRAINT fk_image_library_created_by FOREIGN KEY (created_by) REFERENCES member (id);

-- indexes
CREATE UNIQUE INDEX ux_city_name ON city (lower(name));
CREATE INDEX ix_member_home_city_id ON member (home_city_id);
CREATE INDEX ix_member_convent_city_id ON member (convent_city_id);
CREATE INDEX ix_member_residence_city_id ON member (residence_city_id);
CREATE UNIQUE INDEX ux_member_register_name ON member (lower(register_name));
CREATE UNIQUE INDEX ux_member_email ON member (lower(email));
CREATE UNIQUE INDEX ux_member_pin_hmac ON member (pin_hmac);
CREATE INDEX ix_product_city_id ON product (city_id);
CREATE INDEX ix_purchase_city_id_created_at ON purchase (city_id, created_at DESC);
CREATE INDEX ix_purchase_member_id_created_at ON purchase (member_id, created_at DESC);
CREATE UNIQUE INDEX ux_purchase_request_id ON purchase (request_id);
CREATE INDEX ix_payment_city_id_status_reported_at ON payment (city_id, status, reported_at);
CREATE INDEX ix_payment_member_id_status_reported_at ON payment (member_id, status, reported_at DESC);
CREATE UNIQUE INDEX ux_account_entry_payment_id ON account_entry (payment_id);
-- liikmemaksul kõige rohkem üks MEMBERSHIP_FEE ja üks MEMBERSHIP_FEE_WAIVER rida
CREATE UNIQUE INDEX ux_account_entry_membership_charge_id_type ON account_entry (membership_charge_id, type);
CREATE INDEX ix_member_balance_city_id ON member_balance (city_id);
CREATE INDEX ix_account_entry_member_id_created_at ON account_entry (member_id, created_at DESC);
CREATE UNIQUE INDEX ux_claim_position ON claim (position);
CREATE INDEX ix_claim_member_id_city_id_position ON claim (member_id, city_id, position);
CREATE INDEX ix_claim_batch_id ON claim (batch_id);
CREATE UNIQUE INDEX ux_receipt_position ON receipt (position);
-- kõige rohkem üks rida
CREATE UNIQUE INDEX ux_sheet_import_once ON sheet_import ((true));
CREATE INDEX ix_receipt_member_id_city_id_position ON receipt (member_id, city_id, position);
CREATE UNIQUE INDEX ux_receipt_source_name ON receipt_source (lower(name));
CREATE UNIQUE INDEX ux_purchase_position ON purchase (position);
CREATE INDEX ix_account_entry_claim_id ON account_entry (claim_id);
CREATE INDEX ix_account_entry_receipt_id ON account_entry (receipt_id);
CREATE INDEX ix_account_entry_event_participant_id ON account_entry (event_participant_id);
CREATE INDEX ix_cash_movement_city_id_created_at ON cash_movement (city_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX ux_cash_movement_purchase_id_type ON cash_movement (purchase_id, type) WHERE purchase_id IS NOT NULL;
CREATE INDEX ix_stock_movement_product_id_created_at ON stock_movement (product_id, created_at DESC);
CREATE UNIQUE INDEX ux_member_favourite_member_id_position ON member_favourite (member_id, position);
CREATE UNIQUE INDEX ux_membership_fee_city_id_level_id_valid_from ON membership_fee (city_id, level_id, valid_from);
CREATE UNIQUE INDEX ux_club_fee_city_id_valid_from ON club_fee (city_id, valid_from);
CREATE UNIQUE INDEX ux_membership_charge_member_id_month ON membership_charge (member_id, month);
CREATE INDEX ix_membership_charge_city_id_month ON membership_charge (city_id, month);
CREATE UNIQUE INDEX ux_invoice_city_id_number ON invoice (city_id, number);
CREATE INDEX ix_invoice_city_id_created_at ON invoice (city_id, created_at DESC);
CREATE INDEX ix_invoice_member_id_created_at ON invoice (member_id, created_at DESC);
CREATE UNIQUE INDEX ux_trusted_device_token_hash ON trusted_device (token_hash);
CREATE INDEX ix_trusted_device_city_id ON trusted_device (city_id);
CREATE UNIQUE INDEX ux_organisation_city_id ON organisation (city_id);
CREATE INDEX ix_audit_log_city_id_created_at ON audit_log (city_id, created_at DESC);
CREATE UNIQUE INDEX ux_password_token_token_hash ON password_token (token_hash);
CREATE INDEX ix_password_token_member_id ON password_token (member_id);
CREATE UNIQUE INDEX ux_membership_level_name ON membership_level (lower(name));
CREATE INDEX ix_event_starts_at ON event (starts_at DESC);
CREATE INDEX ix_event_city_id_starts_at ON event (city_id, starts_at DESC);
CREATE UNIQUE INDEX ux_event_level_fee_event_id_level_id_valid_from ON event_level_fee (event_id, level_id, valid_from) NULLS NOT DISTINCT;
CREATE UNIQUE INDEX ux_event_mandatory_level_event_id_level_id ON event_mandatory_level (event_id, level_id);
CREATE UNIQUE INDEX ux_event_participant_event_id_member_id ON event_participant (event_id, member_id);
CREATE INDEX ix_event_participant_member_id ON event_participant (member_id);
CREATE INDEX ix_event_participant_claim_id ON event_participant (claim_id);
CREATE INDEX ix_event_budget_line_event_id_category ON event_budget_line (event_id, category);
CREATE INDEX ix_audit_log_created_at ON audit_log (created_at DESC, id DESC);
CREATE INDEX ix_audit_log_actor_id_created_at ON audit_log (actor_id, created_at DESC);
CREATE INDEX ix_audit_log_category_created_at ON audit_log (category, created_at DESC);
CREATE UNIQUE INDEX ux_role_name ON role (lower(name));
CREATE INDEX ix_role_city_id ON role (city_id);
CREATE INDEX ix_member_role_role_id ON member_role (role_id);
CREATE INDEX ix_valve_report_city_id_created_at ON valve_report (city_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX ux_valve_report_line_valve_report_id_product_id ON valve_report_line (valve_report_id, product_id);
CREATE INDEX ix_image_library_search_name ON image_library (search_name);

-- initial data: viis liikmetaset (adminid saavad ümber nimetada, lisada, järjestada, maha võtta)
-- The first city; the admin renames it and adds the others in the app
INSERT INTO city (name) VALUES ('Tallinn');
INSERT INTO membership_level (name, sort_order) VALUES ('Täisliige', 1);
INSERT INTO membership_level (name, sort_order) VALUES ('Noorliige', 2);
INSERT INTO membership_level (name, sort_order) VALUES ('Vilistlane', 3);
INSERT INTO membership_level (name, sort_order) VALUES ('Toetajaliige', 4);
INSERT INTO membership_level (name, sort_order) VALUES ('Auliige', 5);
-- initial data: laekuri tabeli staatused (B56)
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('ksv!', 6, true, 100);
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('b!vil!', 7, true, 100);
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('lihtl!', 8, false, 50);
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('reb!', 9, false, null);
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('vil!', 10, false, null);
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('lihtvil!', 11, false, null);
INSERT INTO membership_level (name, sort_order, pays_dues, repart_percent) VALUES ('küll!', 12, false, null);
-- initial data: laekuri tabeli allikad (B57)
INSERT INTO receipt_source (name, report_group) VALUES ('Swed Tartu', 'SWED_TARTU');
INSERT INTO receipt_source (name, report_group) VALUES ('Kuluaruanne Tartu', 'SWED_TARTU');
INSERT INTO receipt_source (name, report_group) VALUES ('Swed Tallinn', 'SWED_TALLINN');
INSERT INTO receipt_source (name, report_group) VALUES ('Sularaha', 'OTHER');
INSERT INTO receipt_source (name, report_group) VALUES ('Kuluaruanne', 'OTHER');
INSERT INTO receipt_source (name, report_group) VALUES ('SEB', 'OTHER');
-- initial data: täisliikmed peavad valvet (B47)
INSERT INTO valve_level (city_id, level_id) SELECT c.id, l.id FROM city c CROSS JOIN membership_level l WHERE l.name = 'Täisliige';

-- initial data: ühingu andmete rida, tühi kuni admin täidab (B39)
INSERT INTO organisation (city_id) SELECT id FROM city;

-- End of file.
