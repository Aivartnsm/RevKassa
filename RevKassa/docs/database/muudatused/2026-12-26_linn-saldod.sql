-- Muudatus 2026-12-26 (B53): saldo linna kaupa.
-- Käivita pärast 2026-12-26_linn-uritused.sql.
-- - account_entry.city_id: ostu, makse, liikmemaksu ja ürituse read saavad selle ostu/makse/tasu/ürituse linna,
--   käsitsi parandused esimese linna. Kui kõik on seni olnud ühes linnas, läheb kogu saldo sinna.
-- - member_balance (member_id, city_id, balance_cents) asendab veeru member.balance_cents.
-- Andmeid ei kao: enne veeru kustutamist kontrollitakse, et iga liikme linnade saldod kokku = senine saldo.

BEGIN;

ALTER TABLE account_entry ADD COLUMN city_id bigint;
UPDATE account_entry e SET city_id = coalesce(
    (SELECT p.city_id FROM purchase p WHERE p.id = e.purchase_id),
    (SELECT p.city_id FROM payment p WHERE p.id = e.payment_id),
    (SELECT c.city_id FROM membership_charge c WHERE c.id = e.membership_charge_id),
    (SELECT v.city_id FROM event_participant ep JOIN event v ON v.id = ep.event_id WHERE ep.id = e.event_participant_id),
    (SELECT min(id) FROM city));
ALTER TABLE account_entry ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE account_entry ADD CONSTRAINT fk_account_entry_city_id FOREIGN KEY (city_id) REFERENCES city (id);

CREATE TABLE member_balance (
    member_id     bigint NOT NULL,
    city_id       bigint NOT NULL,
    balance_cents bigint NOT NULL,
    CONSTRAINT member_balance_pk PRIMARY KEY (member_id, city_id)
);
ALTER TABLE member_balance ADD CONSTRAINT fk_member_balance_member_id FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE;
ALTER TABLE member_balance ADD CONSTRAINT fk_member_balance_city_id FOREIGN KEY (city_id) REFERENCES city (id);
CREATE INDEX ix_member_balance_city_id ON member_balance (city_id);
INSERT INTO member_balance (member_id, city_id, balance_cents)
SELECT member_id, city_id, sum(amount_cents) FROM account_entry GROUP BY member_id, city_id;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM member m WHERE m.balance_cents
            <> coalesce((SELECT sum(b.balance_cents) FROM member_balance b WHERE b.member_id = m.id), 0)) THEN
        RAISE EXCEPTION 'member.balance_cents ei võrdu pearaamatu ridade summaga: midagi ei muudetud';
    END IF;
END $$;

ALTER TABLE member DROP COLUMN balance_cents;

COMMIT;
