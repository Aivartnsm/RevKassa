package ee.revkassa.service;

// Why a person's rows go to the city. All but CONVENT and CHOSEN are guesses for the admin to check
public enum SheetCityReasonEnum {
    CONVENT,
    RESIDENCE,
    // Where most of their money was paid
    PAYMENTS,
    // Nothing is known: Tartu
    DEFAULT,
    // The admin's choice
    CHOSEN
}
