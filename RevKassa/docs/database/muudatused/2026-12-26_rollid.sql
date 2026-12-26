-- Muudatus 2026-12-26 (B54): rollid ja õigused.
-- Käivita pärast 2026-12-26_linn-saldod.sql.
-- - role, role_permission, member_role: admini loodud rollid, nende lehtede õigused ja liikmete rollid. Algul tühjad.
-- - audit_log lubab kategooria ROLE.
-- Olemasolevaid andmeid ei muudeta.

BEGIN;

CREATE TABLE role (
    id         bigint      GENERATED ALWAYS AS IDENTITY,
    name       text        NOT NULL,
    -- null = every city
    city_id    bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL DEFAULT 0,
    CONSTRAINT role_pk PRIMARY KEY (id)
);

CREATE TABLE role_permission (
    role_id bigint NOT NULL,
    page    text   NOT NULL,
    level   text   NOT NULL,
    CONSTRAINT role_permission_pk PRIMARY KEY (role_id, page),
    CONSTRAINT ck_role_permission_page CHECK (page IN ('DASHBOARD', 'PAYMENTS', 'CASH', 'INVOICES', 'FEES', 'REPORTS',
        'PRODUCTS', 'DELIVERY', 'STOCKTAKE', 'VALVE', 'IMAGE_LIBRARY', 'EVENTS', 'MEMBERS', 'LOGS', 'DEVICES')),
    CONSTRAINT ck_role_permission_level CHECK (level IN ('VIEW', 'EDIT'))
);

CREATE TABLE member_role (
    member_id bigint NOT NULL,
    role_id   bigint NOT NULL,
    CONSTRAINT member_role_pk PRIMARY KEY (member_id, role_id)
);

ALTER TABLE role ADD CONSTRAINT fk_role_city_id FOREIGN KEY (city_id) REFERENCES city (id);
ALTER TABLE role_permission ADD CONSTRAINT fk_role_permission_role_id FOREIGN KEY (role_id) REFERENCES role (id) ON DELETE CASCADE;
ALTER TABLE member_role ADD CONSTRAINT fk_member_role_member_id FOREIGN KEY (member_id) REFERENCES member (id);
ALTER TABLE member_role ADD CONSTRAINT fk_member_role_role_id FOREIGN KEY (role_id) REFERENCES role (id) ON DELETE CASCADE;

CREATE UNIQUE INDEX ux_role_name ON role (lower(name));
CREATE INDEX ix_role_city_id ON role (city_id);
CREATE INDEX ix_member_role_role_id ON member_role (role_id);

ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_category;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_category CHECK (category IN ('AUTH', 'ORGANISATION', 'MEMBER', 'BALANCE', 'PAYMENT', 'FEE',
        'INVOICE', 'PRODUCT', 'STOCK', 'CASH', 'EVENT', 'LEVEL', 'DEVICE', 'VALVE', 'PURCHASE', 'CITY', 'ROLE'));

COMMIT;
