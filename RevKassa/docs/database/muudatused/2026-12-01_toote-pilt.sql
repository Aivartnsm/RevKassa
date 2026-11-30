-- Muudatus 2026-12-01 (B42): toote pilt ostuvaates.
-- - product.image_version: null = pilti pole; suureneb iga üleslaadimisega (pildi URL-i vahemälu võti).
-- - product_image: serveri vähendatud pilt (max 240x240) andmebaasis, et varukoopia sisaldaks pilte.
-- Andmeid ei kao; olemasolevatel toodetel pilti pole.

BEGIN;

ALTER TABLE product ADD COLUMN image_version integer;

CREATE TABLE product_image (
    product_id   bigint      NOT NULL,
    content_type text        NOT NULL,
    image_data   bytea       NOT NULL,
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT product_image_pk PRIMARY KEY (product_id),
    CONSTRAINT ck_product_image_content_type CHECK (content_type IN ('image/jpeg', 'image/png'))
);
ALTER TABLE product_image ADD CONSTRAINT fk_product_image_product_id FOREIGN KEY (product_id) REFERENCES product (id);

COMMIT;
