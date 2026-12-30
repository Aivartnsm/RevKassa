package ee.revkassa.persistence.claim;

import ee.revkassa.persistence.member.MainUnitEnum;

/**
 * What one member owes in one city or in all of them together.
 */
public interface DebtRow {

    Long getMemberId();

    String getMemberName();

    String getRegisterName();

    String getLevelName();

    MainUnitEnum getMainUnit();

    String getConventCityName();

    Boolean getResigned();

    Boolean getDeceased();

    // Claims that are not fully covered; bar purchases are not counted
    Long getOpenClaimCount();

    // The treasurer's sign: positive = debt, negative = prepaid. The bar counts
    Long getOwedCents();

    // What is left of claims due before today
    Long getOverdueCents();

    String getAgreement();

    String getComment();

    Long getVersion();
}
