package ee.revkassa.infrastructure.security;

/**
 * In which city an admin request needs its right. A request about one record (a payment, an event ...) always needs it
 * in the record's own city, whatever the scope says; see AdminRecordCities.
 */
public enum CityScopeEnum {

    // The city in cityId; without it the first active one, as CityResolver.getAdminCity
    ONE_CITY,

    // cityId narrows the answer to one city; without it the answer covers every city, which needs a role for every city
    ALL_UNLESS_GIVEN,

    // The data is shared by all cities (members, pictures): the right in any one of them is enough
    SHARED
}
