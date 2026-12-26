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

    public static final String PAYMENT_DESCRIPTION = "The city whose balance is paid. Left out: the tablet's city on a "
            + "bar tablet, elsewhere the home city. Any active city, also on a tablet, and an inactive one where the "
            + "member still has a balance; otherwise 403 (errorCode 164). Unknown city: 404 (101).";

    public static final String FILTER_DESCRIPTION = "Only this city's. Left out: every city's, which needs a role for "
            + "every city (or ADMIN). Unknown city: 404 (errorCode 101).";

    private CityParam() {
    }
}
