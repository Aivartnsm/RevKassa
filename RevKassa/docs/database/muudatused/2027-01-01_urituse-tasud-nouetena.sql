-- Muudatus 2027-01-01 (B63): ürituse tasud nõuetena.
-- Käivita pärast 2027-01-01_tabeli-vordlus.sql ja enne uue versiooni käivitamist.
-- - event_participant.claim_id: osaleja võetud tasu nõue. Seni leiti see saldorea kaudu, aga 0 € nõudel saldorida pole.
-- Juba võetud tasud seotakse oma (B57 tehtud) nõudega. Nõuded ja saldod ei muutu.

BEGIN;

ALTER TABLE event_participant ADD COLUMN claim_id bigint;
ALTER TABLE event_participant ADD CONSTRAINT fk_event_participant_claim_id FOREIGN KEY (claim_id) REFERENCES claim (id);
CREATE INDEX ix_event_participant_claim_id ON event_participant (claim_id);

UPDATE event_participant p
SET claim_id = (SELECT c.id FROM claim c
                WHERE c.deleted_at IS NULL AND c.type = 'EVENT'
                  AND EXISTS (SELECT 1 FROM account_entry e WHERE e.claim_id = c.id AND e.event_participant_id = p.id)
                ORDER BY c.position DESC
                LIMIT 1)
WHERE p.status = 'ACTIVE' AND p.charged_at IS NOT NULL;

COMMIT;
