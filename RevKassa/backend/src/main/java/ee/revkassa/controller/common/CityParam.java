package ee.revkassa.controller.common;

/**
 * The optional cityId query parameter of admin requests that work on one city (B52a). See CityResolver.
 */
public final class CityParam {

    public static final String DESCRIPTION = "The city the admin works in. Left out: the first active city "
            + "(until the city picker sends it). Unknown city: 404 (errorCode 101).";

    private CityParam() {
    }
}
