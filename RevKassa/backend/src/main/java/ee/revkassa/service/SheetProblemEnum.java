package ee.revkassa.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * What the admin should know about the sheet before importing it. A blocking one must be corrected in the sheet first.
 */
@Getter
@RequiredArgsConstructor
public enum SheetProblemEnum {

    // A claim or receipt without a readable amount or date, or a claim without a name
    ROW_UNREADABLE(true),
    // Two people of the register have the same name, so their rows cannot be told apart
    NAME_REPEATED(true),
    // Rows of a name that is not in the register: imported as an inactive member
    NOT_IN_REGISTER(false),
    PAYER_MISSING(false),
    DESCRIPTION_MISSING(false),
    EMAIL_MISSING(false),
    EMAIL_UNREADABLE(false),
    // More than one person has it: all of them are imported without an email
    EMAIL_SHARED(false),
    // An account of somebody else already has it
    EMAIL_TAKEN(false),
    // The status is not among the membership levels: the first level is used
    LEVEL_UNKNOWN(false),
    // The end of an exemption is not a date: imported without the exemption
    EXEMPTION_UNREADABLE(false);

    private final boolean blocking;
}
