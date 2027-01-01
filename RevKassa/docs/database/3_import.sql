-- RevKassa arenduse näidisandmed (ainult arenduses, tootmisse ei lähe).
-- Käivita pärast 1_reset_database.sql + 2_create.sql. Andmed klapivad "RevKassa Mockups" lõuendiga.
--
-- Sisselogimine arenduses:
--   PIN-räsi on HMAC-SHA256(võti, PIN) hex-ina; võti arenduses: REVKASSA_PIN_SECRET=dev-pin-secret
--   Parool (Mari, Jaan ja Kaspar): parool123 (bcrypt). Liis ja Rasmus pole parooli veel määranud
--   (ainult PIN baaritahvlis); Rasmusel on kehtiv kutselink: /set-password?token=dev-invite-token
--   Baaritahvel: küpsis REVKASSA_DEVICE=dev-tablet-token (trusted_device "Arenduse tahvel");
--   ilma selleta POST /api/auth/pin → 403.
--
--   id | nimi        | PIN    | roll   | tase         | saldo lõpuks | märkus
--    1 | Mari Tamm   | 482915 | ADMIN  | Täisliige    |   -12,50 €   | mari@example.org
--    2 | Kaspar Kask | 111111 | MEMBER | Täisliige    |   -27,40 €   | ootel kaardimakse 10 €
--    3 | Liis Lepp   | 222222 | MEMBER | Noorliige    |   -29,80 €   | e-posti kirjaviga (arve FAILED)
--    4 | Rasmus Pärn | 333333 | MEMBER | Noorliige    |    -8,20 €   | parooli pole, kutse ootel
--    5 | Jaan Saar   | 555555 | ADMIN  | Vilistlane   |    +4,50 €   | tasust vabastatud, jaan@example.org
--    6 | Kertu Mets  | 666666 | MEMBER | Toetajaliige |     0,00 €   | mitteaktiivne
--
-- Saldod ja laoseisud arvutatakse faili lõpus pearaamatutest (invariandid).

-- member
INSERT INTO member (id, email, display_name, pin_hmac, password_hash, role, active, fee_exempt, level_id, home_city_id, created_at) VALUES (default, 'mari@example.org', 'Mari Tamm', 'ad95f7d83aa4ca2b9739ba000c83cc398f655aa068bed3b22e5632eec411f0ce', '$2a$10$dlOgBYZ9MvgeOjamzay64OZYURBQUPNhRlv8TYAkeaP6dUTbQs6Cq', 'ADMIN', true, false, 1, 1, '2026-08-01 10:00+03');
INSERT INTO member (id, email, display_name, pin_hmac, password_hash, role, active, fee_exempt, level_id, home_city_id, created_at) VALUES (default, 'kaspar@example.org', 'Kaspar Kask', '022a92e11a89a2f073dbbe4578920272870cb113a551e1457781545bc05030b7', '$2a$10$dlOgBYZ9MvgeOjamzay64OZYURBQUPNhRlv8TYAkeaP6dUTbQs6Cq', 'MEMBER', true, false, 1, 1, '2026-08-01 10:00+03');
INSERT INTO member (id, email, display_name, pin_hmac, password_hash, role, active, fee_exempt, level_id, home_city_id, created_at) VALUES (default, 'liis@exmaple.org', 'Liis Lepp', '9b3c5f9d125357687af14cd00913895318a790f3fda196afb95853ed50277632', null, 'MEMBER', true, false, 2, 1, '2026-08-01 10:00+03');
INSERT INTO member (id, email, display_name, pin_hmac, password_hash, role, active, fee_exempt, level_id, home_city_id, created_at) VALUES (default, 'rasmus@example.org', 'Rasmus Pärn', '1e1abb5386b5056d92bba774333a13bad36b18eff9735596da5facff18551109', null, 'MEMBER', true, false, 2, 1, '2026-08-01 10:00+03');
INSERT INTO member (id, email, display_name, pin_hmac, password_hash, role, active, fee_exempt, level_id, home_city_id, created_at) VALUES (default, 'jaan@example.org', 'Jaan Saar', '4a6a484ff1bf6cedf85fe3f515b76c24cd35cceb670babc6f2f0b3018c0c7ff2', '$2a$10$dlOgBYZ9MvgeOjamzay64OZYURBQUPNhRlv8TYAkeaP6dUTbQs6Cq', 'ADMIN', true, true, 3, 1, '2026-07-01 10:00+03');
INSERT INTO member (id, email, display_name, pin_hmac, password_hash, role, active, fee_exempt, level_id, home_city_id, created_at) VALUES (default, 'kertu@example.org', 'Kertu Mets', '02912bc7502f1ef511c112220dd994f0da321635127b3a85e61ea0807f78c97e', null, 'MEMBER', false, false, 4, 1, '2026-08-01 10:00+03');


-- trusted_device (arenduse baaritahvel; token = dev-tablet-token, salvestatud SHA-256 räsina)
INSERT INTO trusted_device (id, name, token_hash, created_by, created_at, last_used_at, revoked_by, revoked_at, city_id) VALUES (default, 'Arenduse tahvel', 'c63597b9cc342bb90ede96dcdd159f7ca789748d66c2b31c7d0a14f40f8764b7', 1, '2026-08-01 10:00+03', null, null, null, 1);
INSERT INTO trusted_device (id, name, token_hash, created_by, created_at, last_used_at, revoked_by, revoked_at, city_id) VALUES (default, 'Vana tahvel', '1570263601ac7b929eb5a12007a13d6cbf4a29c067ea19b7d5080e6531c1c2e3', 1, '2026-07-01 10:00+03', '2026-07-31 22:00+03', 1, '2026-08-01 10:00+03', 1);


-- password_token (Rasmuse kutse; token = dev-invite-token, kehtib arenduses kaua)
INSERT INTO password_token (id, member_id, token_hash, purpose, expires_at, used_at, created_by, created_at) VALUES (default, 4, '2e9ca50506a0df5b98a99b9a21553b7cd128cca83e870205f76323784789e022', 'INVITE', '2099-01-01 00:00+02', null, 1, '2026-11-20 12:00+02');


-- organisation (Mari seadistas; IBAN on Swedbanki näidis-IBAN, kontrollsumma kehtib)
UPDATE organisation SET name = 'MTÜ Näidisklubi', iban = 'EE382200221020145685', updated_by = 1, updated_at = '2026-08-01 10:00+03' WHERE id = 1;

-- product: 12 müügil + Alexander peidetud (laoseis lõpuks: 22, 15, 18, 12, 5, 3, 9, 10, 0, 12, 18, 10, 8).
-- Pildid tulevad pildikogust: docs/database/lae-pildikogu.mjs annab igale tootele pildi failist tootepildid.json
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'A. Le Coq Pilsner', 'Pilsner', 500, 250, 110, 6, 1, true, 'BOTTLE', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'A. Le Coq Premium', 'Lager', 500, 250, 110, 6, 2, true, 'BOTTLE', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Saaremaa Tuulik', 'Hele lager', 500, 280, 130, 6, 3, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Colorado IPA', 'IPA', 500, 450, 240, 6, 4, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Imperial Extra Double Stout', 'Stout', 330, 450, 250, 6, 5, true, 'BOTTLE', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'A. Le Coq Porter', 'Porter', 500, 350, 180, 6, 6, true, 'BOTTLE', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Fizz Original Dry', 'Siider', 330, 350, 170, 6, 7, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'A. Le Coq 0,0', 'Alkoholivaba', 500, 200, 90, 6, 8, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Alexander', 'Lager', 568, 300, null, 6, 13, false, 'CAN', '2026-08-01 10:00+03', '2026-09-30 18:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Double Bock', 'Bock', 500, 270, 160, 6, 9, true, 'BOTTLE', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Saare Taar', 'Tume lager', 500, 300, 140, 6, 10, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Fizz Pear', 'Siider', 500, 380, 190, 6, 11, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');
INSERT INTO product (id, city_id, name, style, volume_ml, price_cents, cost_cents, low_stock_threshold, sort_order, active, shape, created_at, updated_at) VALUES (default, 1, 'Hoggy''s Hard Cider', 'Siider', 500, 400, 200, 6, 12, true, 'CAN', '2026-08-01 10:00+03', '2026-08-01 10:00+03');

-- member_favourite (Mari: Colorado IPA, A. Le Coq Pilsner)
INSERT INTO member_favourite (member_id, product_id, position, created_at) VALUES (1, 4, 0, '2026-08-02 19:00+03');
INSERT INTO member_favourite (member_id, product_id, position, created_at) VALUES (1, 1, 1, '2026-08-02 19:00+03');
INSERT INTO member_favourite (member_id, product_id, position, created_at) VALUES (2, 1, 0, '2026-08-05 20:00+03');
INSERT INTO member_favourite (member_id, product_id, position, created_at) VALUES (2, 7, 1, '2026-08-05 20:00+03');
INSERT INTO member_favourite (member_id, product_id, position, created_at) VALUES (2, 5, 2, '2026-08-05 20:00+03');
INSERT INTO member_favourite (member_id, product_id, position, created_at) VALUES (5, 6, 0, '2026-08-01 12:00+03');


-- purchase (id 5 on tagasi võetud)
-- Mari (1)
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 900, 'COMPLETED', '2026-08-29 19:40+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 840, 'COMPLETED', '2026-09-26 20:15+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 650, 'COMPLETED', '2026-10-01 19:30+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 840, 'COMPLETED', '2026-10-04 20:15+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 450, 'REVERSED', '2026-10-12 21:05+03', '2026-10-12 21:07+03', 1);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 1050, 'COMPLETED', '2026-10-12 21:10+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 1, 1, 500, 'COMPLETED', '2026-10-28 18:42+02', null, null);
-- Kaspar (2)
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 2, 1, 1000, 'COMPLETED', '2026-09-12 21:30+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 2, 1, 1250, 'COMPLETED', '2026-10-03 22:10+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 2, 1, 550, 'COMPLETED', '2026-10-20 20:45+03', null, null);
-- Liis (3)
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 3, 1, 800, 'COMPLETED', '2026-09-20 19:15+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 3, 1, 750, 'COMPLETED', '2026-10-10 20:00+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 3, 1, 1100, 'COMPLETED', '2026-10-24 21:20+03', null, null);
-- Rasmus (4)
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 4, 1, 400, 'COMPLETED', '2026-09-05 18:30+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 4, 1, 530, 'COMPLETED', '2026-10-18 19:50+03', null, null);
-- Jaan (5)
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 5, 1, 900, 'COMPLETED', '2026-09-10 20:00+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 5, 1, 1000, 'COMPLETED', '2026-10-02 21:00+03', null, null);
INSERT INTO purchase (id, member_id, city_id, total_cents, status, created_at, reversed_at, reversed_by) VALUES (default, 5, 1, 650, 'COMPLETED', '2026-10-22 19:10+03', null, null);


-- purchase_line (hind kopeeritud müügi hetkel)
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 1, 4, 2, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 2, 3, 3, 280);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 3, 4, 1, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 3, 8, 1, 200);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 4, 3, 3, 280);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 5, 5, 1, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 6, 6, 1, 550);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 6, 2, 2, 250);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 7, 1, 2, 250);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 8, 1, 4, 250);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 9, 7, 2, 400);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 9, 5, 1, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 10, 6, 1, 550);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 11, 7, 2, 400);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 12, 2, 3, 250);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 13, 4, 2, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 13, 8, 1, 200);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 14, 8, 2, 200);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 15, 3, 1, 280);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 15, 1, 1, 250);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 16, 5, 2, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 17, 6, 1, 550);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 17, 4, 1, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 18, 4, 1, 450);
INSERT INTO purchase_line (id, purchase_id, product_id, quantity, unit_price_cents) VALUES (default, 18, 8, 1, 200);


-- payment (2 ootel adminile, 1 tagasi lükatud)
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 5, 1, 5000, 'BANK_TRANSFER', 'Ettemaks', 'CONFIRMED', '2026-09-01 12:00+03', 5, '2026-09-01 12:00+03', null);
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 3, 1, 970, 'BANK_TRANSFER', 'Liis Lepp september', 'CONFIRMED', '2026-09-24 21:00+03', 1, '2026-09-25 09:30+03', null);
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 1, 1, 2000, 'BANK_TRANSFER', 'Mari Tamm september', 'CONFIRMED', '2026-09-28 18:00+03', 5, '2026-09-29 10:00+03', null);
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 2, 1, 2560, 'BANK_TRANSFER', null, 'CONFIRMED', '2026-09-30 20:00+03', 5, '2026-09-30 22:00+03', null);
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 1, 1, 2000, 'BANK_TRANSFER', 'Mari Tamm oktoober', 'CONFIRMED', '2026-10-09 17:00+03', 5, '2026-10-10 11:00+03', null);
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 3, 1, 1500, 'BANK_TRANSFER', 'Arve 2026-0002', 'REJECTED', '2026-10-20 12:00+03', 1, '2026-10-22 09:00+03', 'Laekumist pangaväljavõttel ei leitud');
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 2, 1, 1000, 'BANK_TRANSFER', null, 'PENDING', '2026-10-27 20:30+02', null, null, null);
INSERT INTO payment (id, member_id, city_id, amount_cents, method, reference, status, reported_at, decided_by, decided_at, decision_note) VALUES (default, 4, 1, 820, 'BANK_TRANSFER', 'Rasmus Pärn', 'PENDING', '2026-10-28 09:15+02', null, null, null);


-- membership_fee (taseme tasu alates septembrist; Auliige 0 €)
INSERT INTO membership_fee (id, city_id, level_id, amount_cents, valid_from, created_by, created_at) VALUES (default, 1, 1, 500, '2026-09-01', 5, '2026-08-15 12:00+03');
INSERT INTO membership_fee (id, city_id, level_id, amount_cents, valid_from, created_by, created_at) VALUES (default, 1, 2, 250, '2026-09-01', 5, '2026-08-15 12:00+03');
INSERT INTO membership_fee (id, city_id, level_id, amount_cents, valid_from, created_by, created_at) VALUES (default, 1, 3, 300, '2026-09-01', 5, '2026-08-15 12:00+03');
INSERT INTO membership_fee (id, city_id, level_id, amount_cents, valid_from, created_by, created_at) VALUES (default, 1, 4, 1000, '2026-09-01', 5, '2026-08-15 12:00+03');
INSERT INTO membership_fee (id, city_id, level_id, amount_cents, valid_from, created_by, created_at) VALUES (default, 1, 5, 0, '2026-09-01', 5, '2026-08-15 12:00+03');


-- membership_charge (september ja oktoober; Jaan vabastatud, Kertu mitteaktiivne; Rasmuse oktoober tühistatud)
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 1, 1, '2026-09-01', 1, 500, 'CHARGED', '2026-09-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 2, 1, '2026-09-01', 1, 500, 'CHARGED', '2026-09-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 3, 1, '2026-09-01', 2, 250, 'CHARGED', '2026-09-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 4, 1, '2026-09-01', 2, 250, 'CHARGED', '2026-09-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 1, 1, '2026-10-01', 1, 500, 'CHARGED', '2026-10-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 2, 1, '2026-10-01', 1, 500, 'CHARGED', '2026-10-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 3, 1, '2026-10-01', 2, 250, 'CHARGED', '2026-10-01 06:00+03', null, null, null);
INSERT INTO membership_charge (id, member_id, city_id, month, level_id, amount_cents, status, created_at, waived_by, waived_at, waive_note) VALUES (default, 4, 1, '2026-10-01', 2, 250, 'WAIVED', '2026-10-01 06:00+03', 5, '2026-10-06 12:00+03', 'Juhatuse otsus, oktoobris tasuta');


-- invoice (Kaspar sai arve alla 7 päeva tagasi → vaikimisi valimata; Liisi aadressil kirjaviga → FAILED)
INSERT INTO invoice (id, city_id, number, member_id, email_to, amount_cents, due_date, status, error, sent_by, created_at, sent_at) VALUES (default, 1, '2026-0001', 2, 'kaspar@example.org', 1500, '2026-09-29', 'SENT', null, 5, '2026-09-15 12:00+03', '2026-09-15 12:00+03');
INSERT INTO invoice (id, city_id, number, member_id, email_to, amount_cents, due_date, status, error, sent_by, created_at, sent_at) VALUES (default, 1, '2026-0002', 3, 'liis@exmaple.org', 1080, '2026-10-26', 'FAILED', '550 5.1.1 postkasti ei leitud – kontrolli aadressi', 1, '2026-10-12 12:00+03', null);
INSERT INTO invoice (id, city_id, number, member_id, email_to, amount_cents, due_date, status, error, sent_by, created_at, sent_at) VALUES (default, 1, '2026-0003', 2, 'kaspar@example.org', 2740, '2026-11-04', 'SENT', null, 5, '2026-10-21 12:00+03', '2026-10-21 12:00+03');


-- event
INSERT INTO event (id, city_id, name, starts_at, location, description, status, signup_open, created_by, created_at, updated_at) VALUES (default, 1, 'Jõulupidu 2026', '2026-12-12 19:00+02', 'Klubiruum', 'Aasta lõpu pidu õhtusöögi ja muusikaga.', 'PUBLISHED', true, 5, '2026-10-01 12:00+03', '2026-10-01 12:00+03');
INSERT INTO event (id, city_id, name, starts_at, location, description, status, signup_open, created_by, created_at, updated_at) VALUES (default, 1, 'Õllematk Tartusse', '2026-11-14 10:00+02', 'Tartu', 'Bussiga kahte väikepruulikotta.', 'PUBLISHED', true, 5, '2026-10-15 12:00+03', '2026-10-15 12:00+03');
INSERT INTO event (id, city_id, name, starts_at, location, description, status, signup_open, created_by, created_at, updated_at) VALUES (default, 1, 'Sügisene mälumäng', '2026-10-09 19:00+03', 'Klubiruum', 'Jäi osalejate puudusel ära.', 'CANCELLED', false, 1, '2026-09-20 12:00+03', '2026-10-05 12:00+03');
INSERT INTO event (id, city_id, name, starts_at, location, description, status, signup_open, created_by, created_at, updated_at) VALUES (default, 1, 'Kevadine väljasõit', '2027-05-15 10:00+03', 'Lahemaa', 'Mustand: liikmed seda veel ei näe.', 'DRAFT', false, 1, '2026-11-20 12:00+02', '2026-11-20 12:00+02');


-- event_level_fee (rea puudumine = 0 €; valid_from null = algusest, Jõulupeol hind tõuseb 01.12 ja peopäeval)
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 1, null, 1500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 2, null, 800);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 3, null, 2000);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 4, null, 1500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 1, '2026-12-01', 2500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 2, '2026-12-01', 1500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 3, '2026-12-01', 3000);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 4, '2026-12-01', 2500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 1, '2026-12-12', 4000);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 2, '2026-12-12', 2500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 3, '2026-12-12', 4500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 1, 4, '2026-12-12', 4000);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 2, 1, null, 2500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 2, 2, null, 2000);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 2, 3, null, 2500);
INSERT INTO event_level_fee (id, event_id, level_id, valid_from, amount_cents) VALUES (default, 2, 4, null, 2500);


-- event_participant (Jõulupidu: 4 aktiivset, kõigilt tasu võetud; Rasmus lisati, temalt võeti tasu ja ta eemaldati)
INSERT INTO event_participant (id, event_id, member_id, level_id, fee_cents, status, added_by, added_at, removed_at, charged_at) VALUES (default, 1, 5, 3, 2000, 'ACTIVE', 5, '2026-10-02 12:00+03', null, '2026-10-02 12:00+03');
INSERT INTO event_participant (id, event_id, member_id, level_id, fee_cents, status, added_by, added_at, removed_at, charged_at) VALUES (default, 1, 1, 1, 1500, 'ACTIVE', 5, '2026-10-12 18:00+03', null, '2026-10-12 18:00+03');
INSERT INTO event_participant (id, event_id, member_id, level_id, fee_cents, status, added_by, added_at, removed_at, charged_at) VALUES (default, 1, 3, 2, 800, 'ACTIVE', 1, '2026-10-14 15:00+03', null, '2026-10-14 15:00+03');
INSERT INTO event_participant (id, event_id, member_id, level_id, fee_cents, status, added_by, added_at, removed_at, charged_at) VALUES (default, 1, 2, 1, 1500, 'ACTIVE', 2, '2026-10-15 20:00+03', null, '2026-10-15 20:00+03');
INSERT INTO event_participant (id, event_id, member_id, level_id, fee_cents, status, added_by, added_at, removed_at, charged_at) VALUES (default, 1, 4, 2, 800, 'REMOVED', 1, '2026-10-13 16:00+03', '2026-10-16 10:00+03', '2026-10-13 16:00+03');


-- event_budget_line
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 1, 'DRINKS', 'A. Le Coq Premium, 3 kasti', 9000, null, null, 'MANUAL', 0, 5, '2026-10-02 12:00+03', '2026-10-02 12:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 1, 'FOOD', 'Õhtusöök, toitlustaja', 30000, null, 'Pakkumine küsitud', 'MANUAL', 1, 5, '2026-10-02 12:00+03', '2026-10-02 12:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 1, 'SNACKS', 'Piparkoogid ja suupisted', 2500, null, null, 'AI', 2, 5, '2026-10-03 12:00+03', '2026-10-03 12:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 1, 'ENTERTAINMENT', 'DJ', 15000, null, null, 'MANUAL', 3, 5, '2026-10-02 12:00+03', '2026-10-02 12:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 1, 'VENUE', 'Klubiruum', 0, 0, 'Oma ruum, tasuta', 'MANUAL', 4, 5, '2026-10-02 12:00+03', '2026-10-02 12:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 1, 'DECORATION', 'Kuuseehted ja küünlad', 2500, 2180, 'Ostetud 20.10', 'MANUAL', 5, 1, '2026-10-02 12:00+03', '2026-10-20 18:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 2, 'OTHER', 'Bussi rent', 35000, null, null, 'MANUAL', 0, 5, '2026-10-15 12:00+03', '2026-10-15 12:00+03');
INSERT INTO event_budget_line (id, event_id, category, description, planned_cents, actual_cents, note, source, sort_order, created_by, created_at, updated_at) VALUES (default, 2, 'ENTERTAINMENT', 'Pruulikodade tuurid', 20000, null, '2 × 10 € inimese kohta', 'MANUAL', 1, 5, '2026-10-15 12:00+03', '2026-10-15 12:00+03');


-- account_entry (rahapearaamat; summa märgiga)
-- Mari (1) → -1250
-- piirang tuleb faili lõpus tagasi, kui nõuded ja laekumised on tehtud (B57)
ALTER TABLE account_entry DROP CONSTRAINT ck_account_entry_claim_or_receipt;
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'ADJUSTMENT', 2030, null, null, null, null, 'Algsaldo vanast vihikust', 5, '2026-08-01 10:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -900, 1, null, null, null, null, 1, '2026-08-29 19:40+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'MEMBERSHIP_FEE', -500, null, null, 1, null, null, null, '2026-09-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -840, 2, null, null, null, null, 1, '2026-09-26 20:15+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PAYMENT', 2000, null, 3, null, null, null, 5, '2026-09-29 10:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'MEMBERSHIP_FEE', -500, null, null, 5, null, null, null, '2026-10-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -650, 3, null, null, null, null, 1, '2026-10-01 19:30+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -840, 4, null, null, null, null, 1, '2026-10-04 20:15+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PAYMENT', 2000, null, 5, null, null, null, 5, '2026-10-10 11:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'EVENT_FEE', -1500, null, null, null, 2, null, 5, '2026-10-12 18:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -450, 5, null, null, null, null, 1, '2026-10-12 21:05+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE_REVERSAL', 450, 5, null, null, null, null, 1, '2026-10-12 21:07+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -1050, 6, null, null, null, null, 1, '2026-10-12 21:10+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 1, 1, 'PURCHASE', -500, 7, null, null, null, null, 1, '2026-10-28 18:42+02');
-- Kaspar (2) → -2740
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'MEMBERSHIP_FEE', -500, null, null, 2, null, null, null, '2026-09-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'PURCHASE', -1000, 8, null, null, null, null, 2, '2026-09-12 21:30+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'PAYMENT', 2560, null, 4, null, null, null, 5, '2026-09-30 22:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'MEMBERSHIP_FEE', -500, null, null, 6, null, null, null, '2026-10-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'PURCHASE', -1250, 9, null, null, null, null, 2, '2026-10-03 22:10+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'EVENT_FEE', -1500, null, null, null, 4, null, 2, '2026-10-15 20:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 2, 1, 'PURCHASE', -550, 10, null, null, null, null, 2, '2026-10-20 20:45+03');
-- Liis (3) → -2980
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'MEMBERSHIP_FEE', -250, null, null, 3, null, null, null, '2026-09-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'PURCHASE', -800, 11, null, null, null, null, 3, '2026-09-20 19:15+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'PAYMENT', 970, null, 2, null, null, null, 1, '2026-09-25 09:30+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'MEMBERSHIP_FEE', -250, null, null, 7, null, null, null, '2026-10-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'PURCHASE', -750, 12, null, null, null, null, 3, '2026-10-10 20:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'EVENT_FEE', -800, null, null, null, 3, null, 1, '2026-10-14 15:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 3, 1, 'PURCHASE', -1100, 13, null, null, null, null, 3, '2026-10-24 21:20+03');
-- Rasmus (4) → -820
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'MEMBERSHIP_FEE', -250, null, null, 4, null, null, null, '2026-09-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'PURCHASE', -400, 14, null, null, null, null, 4, '2026-09-05 18:30+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'MEMBERSHIP_FEE', -250, null, null, 8, null, null, null, '2026-10-01 06:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'ADJUSTMENT', 360, null, null, null, null, 'Sularaha üle antud Jaanile 05.10', 5, '2026-10-05 21:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'MEMBERSHIP_FEE_WAIVER', 250, null, null, 8, null, 'Juhatuse otsus, oktoobris tasuta', 5, '2026-10-06 12:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'EVENT_FEE', -800, null, null, null, 5, null, 1, '2026-10-13 16:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'EVENT_FEE_REVERSAL', 800, null, null, null, 5, null, 5, '2026-10-16 10:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 4, 1, 'PURCHASE', -530, 15, null, null, null, null, 4, '2026-10-18 19:50+03');
-- Jaan (5) → +450
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 5, 1, 'PAYMENT', 5000, null, 1, null, null, null, 5, '2026-09-01 12:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 5, 1, 'PURCHASE', -900, 16, null, null, null, null, 5, '2026-09-10 20:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 5, 1, 'EVENT_FEE', -2000, null, null, null, 1, null, 5, '2026-10-02 12:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 5, 1, 'PURCHASE', -1000, 17, null, null, null, null, 5, '2026-10-02 21:00+03');
INSERT INTO account_entry (id, member_id, city_id, type, amount_cents, purchase_id, payment_id, membership_charge_id, event_participant_id, note, created_by, created_at) VALUES (default, 5, 1, 'PURCHASE', -650, 18, null, null, null, null, 5, '2026-10-22 19:10+03');


-- stock_movement (laopearaamat)
-- tarned
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 1, 'DELIVERY', 24, 150, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 2, 'DELIVERY', 20, 145, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 3, 'DELIVERY', 25, 170, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'DELIVERY', 12, 280, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 5, 'DELIVERY', 8, 290, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 6, 'DELIVERY', 6, 360, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 7, 'DELIVERY', 12, 250, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 8, 'DELIVERY', 15, 90, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 9, 'DELIVERY', 6, 160, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 10, 'DELIVERY', 12, 160, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 11, 'DELIVERY', 18, 140, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 12, 'DELIVERY', 10, 190, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 13, 'DELIVERY', 8, 200, null, null, 5, '2026-08-01 11:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 1, 'DELIVERY', 6, 150, null, null, 1, '2026-10-15 17:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'DELIVERY', 7, 280, null, null, 1, '2026-10-15 17:00+03');
-- müügid (created_by = ostja)
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'SALE', -2, null, 1, null, 1, '2026-08-29 19:40+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 3, 'SALE', -3, null, 2, null, 1, '2026-09-26 20:15+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'SALE', -1, null, 3, null, 1, '2026-10-01 19:30+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 8, 'SALE', -1, null, 3, null, 1, '2026-10-01 19:30+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 3, 'SALE', -3, null, 4, null, 1, '2026-10-04 20:15+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 5, 'SALE', -1, null, 5, null, 1, '2026-10-12 21:05+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 5, 'SALE_REVERSAL', 1, null, 5, null, 1, '2026-10-12 21:07+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 6, 'SALE', -1, null, 6, null, 1, '2026-10-12 21:10+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 2, 'SALE', -2, null, 6, null, 1, '2026-10-12 21:10+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 1, 'SALE', -2, null, 7, null, 1, '2026-10-28 18:42+02');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 1, 'SALE', -4, null, 8, null, 2, '2026-09-12 21:30+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 7, 'SALE', -2, null, 9, null, 2, '2026-10-03 22:10+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 5, 'SALE', -1, null, 9, null, 2, '2026-10-03 22:10+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 6, 'SALE', -1, null, 10, null, 2, '2026-10-20 20:45+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 7, 'SALE', -2, null, 11, null, 3, '2026-09-20 19:15+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 2, 'SALE', -3, null, 12, null, 3, '2026-10-10 20:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'SALE', -2, null, 13, null, 3, '2026-10-24 21:20+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 8, 'SALE', -1, null, 13, null, 3, '2026-10-24 21:20+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 8, 'SALE', -2, null, 14, null, 4, '2026-09-05 18:30+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 3, 'SALE', -1, null, 15, null, 4, '2026-10-18 19:50+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 1, 'SALE', -1, null, 15, null, 4, '2026-10-18 19:50+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 5, 'SALE', -2, null, 16, null, 5, '2026-09-10 20:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 6, 'SALE', -1, null, 17, null, 5, '2026-10-02 21:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'SALE', -1, null, 17, null, 5, '2026-10-02 21:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 4, 'SALE', -1, null, 18, null, 5, '2026-10-22 19:10+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 8, 'SALE', -1, null, 18, null, 5, '2026-10-22 19:10+03');
-- inventuur ja mahakandmised
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 9, 'WRITE_OFF', -6, null, null, 'Aegunud, toode müügist maas', 5, '2026-09-30 18:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 1, 'WRITE_OFF', -1, null, null, 'Pudel katki', 1, '2026-10-20 21:00+03');
INSERT INTO stock_movement (id, product_id, type, quantity_delta, unit_cost_cents, purchase_id, note, created_by, created_at) VALUES (default, 7, 'STOCKTAKE', 1, null, null, 'Inventuur: loeti 9', 5, '2026-10-25 12:00+03');


-- vahemälud pearaamatutest (invariandid: balance_cents = sum(amount_cents), stock_qty = sum(quantity_delta))
INSERT INTO member_balance (member_id, city_id, balance_cents) SELECT member_id, city_id, sum(amount_cents) FROM account_entry GROUP BY member_id, city_id;
UPDATE product p SET stock_qty = coalesce((SELECT sum(s.quantity_delta) FROM stock_movement s WHERE s.product_id = p.id), 0);

-- nõuded ja laekumised pearaamatust (B57), sama plokk nagu muudatusskriptis 2026-12-29_nouded-ja-laekumised.sql.
-- Ridade lisamise ajal pole viiteid veel olemas, seega piirang tehakse uuesti pärast plokki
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
-- Osalejate võetud tasude nõuded
UPDATE event_participant p
SET claim_id = (SELECT c.id FROM claim c
                WHERE c.deleted_at IS NULL AND c.type = 'EVENT'
                  AND EXISTS (SELECT 1 FROM account_entry e WHERE e.claim_id = c.id AND e.event_participant_id = p.id)
                ORDER BY c.position DESC
                LIMIT 1)
WHERE p.status = 'ACTIVE' AND p.charged_at IS NOT NULL;

ALTER TABLE account_entry ADD CONSTRAINT ck_account_entry_claim_or_receipt CHECK (num_nonnulls(claim_id, receipt_id) = CASE WHEN type IN ('PURCHASE', 'PURCHASE_REVERSAL') THEN 0 ELSE 1 END);
