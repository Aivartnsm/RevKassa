package ee.revkassa.service;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;

/**
 * One member the import makes or fills in.
 *
 * @param name    "Perenimi, Eesnimi" as in the sheet
 * @param person  null = only the name is known: it has rows but is not in the register
 * @param account the account that gets the rows; null = a new member
 * @param email   what a new member gets; null = none
 * @param city    where all of their rows go
 */
public record SheetMember(String name, SheetPerson person, Member account, String email, MembershipLevel level, City city,
                          SheetCityReasonEnum cityReason) {

    // "Eesnimi Perenimi"
    public String displayName() {
        if (person != null && person.firstName() != null && person.lastName() != null) {
            return person.firstName() + " " + person.lastName();
        }
        String[] parts = name.split(",", 2);
        return parts.length == 2 && !parts[1].isBlank() ? parts[1].strip() + " " + parts[0].strip() : name;
    }
}
