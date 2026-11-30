-- Muudatus 2026-12-01 (B44): kohustuslik osalemine taseme järgi.
-- - event_mandatory_level: tasemed, kelle liikmed lisatakse ürituse avaldamisel osalejateks.
-- Andmeid ei kao; olemasolevatel üritustel kohustuslikke tasemeid pole.

BEGIN;

-- Levels whose members must take part: they are added as participants when the event is published
CREATE TABLE event_mandatory_level (
    id       bigint GENERATED ALWAYS AS IDENTITY,
    event_id bigint NOT NULL,
    level_id bigint NOT NULL,
    CONSTRAINT event_mandatory_level_pk PRIMARY KEY (id)
);
ALTER TABLE event_mandatory_level ADD CONSTRAINT fk_event_mandatory_level_event_id FOREIGN KEY (event_id) REFERENCES event (id);
ALTER TABLE event_mandatory_level ADD CONSTRAINT fk_event_mandatory_level_level_id FOREIGN KEY (level_id) REFERENCES membership_level (id);
CREATE UNIQUE INDEX ux_event_mandatory_level_event_id_level_id ON event_mandatory_level (event_id, level_id);

COMMIT;
