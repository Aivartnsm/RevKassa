-- Muudatus 2026-12-26 (B52e): üritused linna kaupa.
-- Käivita pärast 2026-12-25_linn-tasud-arved.sql.
-- - event.city_id: olemasolevad üritused esimesse linna. Osalejad, tasud ja eelarve ei muutu.
-- Andmeid ei kao.

BEGIN;

ALTER TABLE event ADD COLUMN city_id bigint;
UPDATE event SET city_id = (SELECT min(id) FROM city);
ALTER TABLE event ALTER COLUMN city_id SET NOT NULL;
ALTER TABLE event ADD CONSTRAINT fk_event_city_id FOREIGN KEY (city_id) REFERENCES city (id);
CREATE INDEX ix_event_city_id_starts_at ON event (city_id, starts_at DESC);

COMMIT;
