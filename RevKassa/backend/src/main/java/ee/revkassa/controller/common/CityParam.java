package ee.revkassa.controller.common;

/**
 * The optional cityId query parameter of requests that work on one city (B52a). See CityResolver.
 */
public final class CityParam {

    public static final String DESCRIPTION = "The city the admin works in. Left out: the first active city "
            + "(until the city picker sends it). Unknown city: 404 (errorCode 101).";

    public static final String MEMBER_DESCRIPTION = "The city the member picked on a phone. Left out: the home city. "
            + "On a bar tablet it is ignored: the tablet's city always applies. Inactive city: 403 (errorCode 164), "
            + "unknown city: 404 (101).";

    private CityParam() {
    }
}
