package ee.revkassa.service;

import java.time.LocalDate;

/**
 * One person of the sheet's page "Andmed": only what the app keeps (docs/LAEKURI-TABEL.md 9). Empty cells are null.
 *
 * @param status          the level's name, or "er" (resigned) or "juhtser" (disciplined for now): then baseStatus is the level
 * @param resigned        there is something in the resignation date cell, also "?"
 * @param resignedOn      null when the date is not known
 * @param duesExemptUntil Member.UNLIMITED = no end
 */
public record SheetPerson(int row, String name, String firstName, String lastName, String email, String status, String baseStatus,
                          String mainUnit, String convent, String residence, boolean resigned, LocalDate resignedOn, boolean alive,
                          boolean clubMember, boolean disciplined, String agreement, LocalDate duesExemptUntil,
                          LocalDate repartExemptUntil) {

    private static final String ACTIVE_UNIT = "Tegevkonvent";
    private static final String ALUMNI_UNIT = "Vilistlaskogu";

    public boolean isOfActiveUnit() {
        return ACTIVE_UNIT.equalsIgnoreCase(mainUnit);
    }

    public boolean isOfAlumniUnit() {
        return ALUMNI_UNIT.equalsIgnoreCase(mainUnit);
    }

    // In one of the units now: imported also without any claims or receipts
    public boolean belongsToUnit() {
        return alive && !resigned && (isOfActiveUnit() || isOfAlumniUnit());
    }
}
