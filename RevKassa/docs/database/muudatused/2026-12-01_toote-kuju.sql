-- Muudatus 2026-12-01 (B48): toote kuju ja etiketi värv.
-- - product.shape: BOTTLE | CAN — nii joonistab ostuvaade toote, millel pilti pole. Olemasolevad: alla 500 ml purk,
--   muu (ka teadmata maht) pudel.
-- - product.label_color: #RRGGBB, valikuline (puudub = hall etikett).
-- Andmeid ei kao.

BEGIN;

ALTER TABLE product ADD COLUMN shape text NOT NULL DEFAULT 'BOTTLE';
ALTER TABLE product ADD COLUMN label_color text;
ALTER TABLE product ADD CONSTRAINT ck_product_shape CHECK (shape IN ('BOTTLE', 'CAN'));
ALTER TABLE product ADD CONSTRAINT ck_product_label_color CHECK (label_color ~ '^#[0-9A-F]{6}$');
UPDATE product SET shape = 'CAN' WHERE volume_ml < 500;

COMMIT;
