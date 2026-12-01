-- Muudatus 2026-12-01 (B50): pildikogu.
-- - image_library: väljalõigatud tootepildid, mille hulgast admin tootele pildi valib (valik kopeeritakse tootele).
--   Algab tühjalt; admin laeb pildid üles lehel "Pildikogu".
-- Andmeid ei kao.

BEGIN;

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
ALTER TABLE image_library ADD CONSTRAINT fk_image_library_created_by FOREIGN KEY (created_by) REFERENCES member (id);
CREATE INDEX ix_image_library_search_name ON image_library (search_name);

COMMIT;
