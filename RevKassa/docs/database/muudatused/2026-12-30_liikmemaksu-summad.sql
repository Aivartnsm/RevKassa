-- Muudatus 2026-12-30 (B61): laekuri lisatava liikmemaksu summad linna kaupa.
-- Käivita pärast 2026-12-30_nouete-ja-laekumiste-oigused.sql ja enne uue versiooni käivitamist.
-- - organisation.dues_cents (15 €) ja club_dues_cents (30-klubi, 30 €), muudetavad liikmemaksu lehel.
-- Rakendus ei võta enam ise kuutasu. membership_charge, membership_fee, club_fee ja member.fee_exempt jäävad ajalooks alles.
-- Saldod, nõuded ja vanad tasud ei muutu.

BEGIN;

ALTER TABLE organisation ADD COLUMN dues_cents bigint NOT NULL DEFAULT 1500;
ALTER TABLE organisation ADD COLUMN club_dues_cents bigint NOT NULL DEFAULT 3000;
ALTER TABLE organisation ADD CONSTRAINT ck_organisation_dues_cents CHECK (dues_cents > 0);
ALTER TABLE organisation ADD CONSTRAINT ck_organisation_club_dues_cents CHECK (club_dues_cents > 0);

COMMIT;
