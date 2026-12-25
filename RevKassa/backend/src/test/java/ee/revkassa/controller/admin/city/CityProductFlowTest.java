package ee.revkassa.controller.admin.city;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B52b: products, stock, purchases, favourites and the figures made of them belong to one city. Another city's
 * product cannot be seen, bought or changed. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class CityProductFlowTest {

    private static final int START_STOCK = 20;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private DeviceService deviceService;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private Member member;
    private MockHttpSession adminSession;
    private MockHttpSession memberSession;
    private City home;
    private City other;
    private Product homeBeer;
    private Product otherBeer;

    // The member's home city sells homeBeer (2,50 €), the other city otherBeer (4,00 €)
    @BeforeEach
    void createTwoCitiesWithAProductEach() throws Exception {
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        memberSession = testSessions.passwordSession(member);
        home = member.getHomeCity();
        other = testData.city("Tartu " + UUID.randomUUID(), true);
        homeBeer = testData.product("Kodulinna õlu", 250, 900, true, home);
        otherBeer = testData.product("Teise linna õlu", 400, 900, true, other);
        forget();
        deliver(home, homeBeer).andExpect(status().isCreated());
        deliver(other, otherBeer).andExpect(status().isCreated());
    }

    // ---- admin: products ----

    @Test
    void adminProducts_listOnlyThatCitys() throws Exception {
        assertThat(idsIn(send(in(other, get("/api/admin/products")), adminSession), "$[*].id"))
                .containsExactly(id(otherBeer));
        assertThat(idsIn(send(in(home, get("/api/admin/products")), adminSession), "$[*].id"))
                .contains(id(homeBeer)).doesNotContain(id(otherBeer));
    }

    @Test
    void createProduct_goesToTheGivenCityAndIsLoggedThere() throws Exception {
        String json = sendJson(in(other, post("/api/admin/products")), adminSession, productJson("Uus õlu", null))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        Product created = entityManager.find(Product.class, ((Number) JsonPath.read(json, "$.id")).longValue());
        assertThat(created.getCity().getId()).isEqualTo(other.getId());
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @Test
    void updateProduct_keepsItsOwnCityWhateverIsAsked() throws Exception {
        long version = entityManager.find(Product.class, otherBeer.getId()).getVersion();

        sendJson(in(home, put("/api/admin/products/" + otherBeer.getId())), adminSession, productJson("Uus nimi", version))
                .andExpect(status().isOk());

        assertThat(entityManager.find(Product.class, otherBeer.getId()).getCity().getId()).isEqualTo(other.getId());
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/admin/products", "/api/admin/dashboard", "/api/admin/reports/sales"})
    void adminPages_unknownCity_return404(String path) throws Exception {
        send(get(path).param("cityId", String.valueOf(Long.MAX_VALUE)), adminSession)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));
    }

    // ---- admin: stock ----

    @ParameterizedTest
    @ValueSource(strings = {
            "deliveries|{\"lines\":[{\"productId\":HOME,\"quantity\":5},{\"productId\":OTHER,\"quantity\":5}]}",
            "stocktake|{\"lines\":[{\"productId\":HOME,\"countedQty\":5},{\"productId\":OTHER,\"countedQty\":5}]}",
            "write-offs|{\"note\":\"katki\",\"lines\":[{\"productId\":HOME,\"quantity\":5},{\"productId\":OTHER,\"quantity\":5}]}"})
    void stockChange_withAnotherCitysProduct_returns404AndChangesNothing(String pathAndBody) throws Exception {
        String[] parts = pathAndBody.split("\\|");
        String body = parts[1].replace("HOME", homeBeer.getId().toString()).replace("OTHER", otherBeer.getId().toString());

        sendJson(in(home, post("/api/admin/stock/" + parts[0])), adminSession, body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));

        assertThat(stockOf(homeBeer)).isEqualTo(START_STOCK);
        assertThat(stockOf(otherBeer)).isEqualTo(START_STOCK);
    }

    @Test
    void delivery_isLoggedWithItsCity() throws Exception {
        deliver(other, otherBeer).andExpect(status().isCreated());

        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    // ---- member: products ----

    @Test
    void products_onAPhone_areTheHomeCitysOrTheChosenOnes() throws Exception {
        assertThat(idsIn(send(get("/api/products"), memberSession), "$[*].id"))
                .contains(id(homeBeer)).doesNotContain(id(otherBeer));
        assertThat(idsIn(send(in(other, get("/api/products")), memberSession), "$[*].id"))
                .containsExactly(id(otherBeer));
    }

    @Test
    void products_onATablet_areTheTabletsCitysWhateverIsAsked() throws Exception {
        assertThat(idsIn(send(in(home, get("/api/products")).cookie(tabletIn(other)), memberSession), "$[*].id"))
                .containsExactly(id(otherBeer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/products", "/api/me/favourites"})
    void memberPages_inactiveCity_return403AndUnknown404(String path) throws Exception {
        City closed = testData.city("Suletud " + UUID.randomUUID(), false);

        send(in(closed, get(path)), memberSession)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(164));
        send(get(path).param("cityId", String.valueOf(Long.MAX_VALUE)), memberSession)
                .andExpect(status().isNotFound());
    }

    // ---- member: buying ----

    @Test
    void buying_anotherCitysProduct_returns404AndChargesNothing() throws Exception {
        buy(post("/api/purchases"), otherBeer, 400)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value(101));

        assertThat(purchasesOfMember()).isEmpty();
        assertThat(stockOf(otherBeer)).isEqualTo(START_STOCK);
        assertThat(entityManager.find(Member.class, member.getId()).getBalanceCents()).isZero();
    }

    @Test
    void buying_onATablet_refusesTheHomeCitysProductEvenWhenAsked() throws Exception {
        buy(in(home, post("/api/purchases")).cookie(tabletIn(other)), homeBeer, 250)
                .andExpect(status().isNotFound());

        assertThat(purchasesOfMember()).isEmpty();
    }

    @Test
    void buying_onATablet_isRecordedInTheTabletsCity() throws Exception {
        buy(post("/api/purchases").cookie(tabletIn(other)), otherBeer, 400).andExpect(status().isCreated());

        assertThat(purchasesOfMember()).singleElement()
                .satisfies(purchase -> assertThat(purchase.getCity().getId()).isEqualTo(other.getId()));
        assertThat(stockOf(otherBeer)).isEqualTo(START_STOCK - 1);
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    @Test
    void undo_fromAnotherCity_givesTheStockBackWhereItWasBought() throws Exception {
        buy(in(other, post("/api/purchases")), otherBeer, 400).andExpect(status().isCreated());
        long purchaseId = purchasesOfMember().getFirst().getId();

        send(post("/api/purchases/" + purchaseId + "/undo"), memberSession).andExpect(status().isOk());

        assertThat(stockOf(otherBeer)).isEqualTo(START_STOCK);
        assertThat(lastLogEntry().getCity().getId()).isEqualTo(other.getId());
    }

    // ---- member: favourites ----

    @Test
    void favourites_eachCityHasItsOwnList() throws Exception {
        saveFavourites(home, homeBeer).andExpect(status().isOk());
        saveFavourites(other, otherBeer).andExpect(status().isOk())
                .andExpect(jsonPath("$.productIds[0]").value(id(otherBeer)));

        saveFavourites(home).andExpect(status().isOk()).andExpect(jsonPath("$.productIds.length()").value(0));

        assertThat(idsIn(send(in(other, get("/api/me/favourites")), memberSession), "$.productIds[*]"))
                .containsExactly(id(otherBeer));
    }

    @Test
    void favourites_anotherCitysProduct_returns400() throws Exception {
        saveFavourites(home, otherBeer)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(130));
    }

    // ---- figures ----

    @Test
    void salesReport_countsOnlyThatCitysSales() throws Exception {
        buy(in(other, post("/api/purchases")), otherBeer, 400).andExpect(status().isCreated());
        buy(post("/api/purchases"), homeBeer, 250).andExpect(status().isCreated());

        ResultActions report = send(in(other, get("/api/admin/reports/sales")), adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(1))
                .andExpect(jsonPath("$.totalRevenueCents").value(400));

        assertThat(idsIn(report, "$.products[*].productId")).containsExactly(id(otherBeer));
    }

    @Test
    void dashboard_showsOnlyThatCitysStockAndSales() throws Exception {
        Product homeLow = testData.product("Kodulinna otsas", 300, 901, true, home);
        Product otherLow = testData.product("Teise linna otsas", 300, 901, true, other);
        buy(in(other, post("/api/purchases")), otherBeer, 400).andExpect(status().isCreated());
        buy(post("/api/purchases"), homeBeer, 250).andExpect(status().isCreated());

        ResultActions dashboard = send(in(other, get("/api/admin/dashboard")), adminSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStockCount").value(1))
                .andExpect(jsonPath("$.recentPurchases.length()").value(1))
                .andExpect(jsonPath("$.recentPurchases[0].totalCents").value(400));

        assertThat(idsIn(dashboard, "$.stockToCheck[*].productId"))
                .containsExactly(id(otherLow)).doesNotContain(id(homeLow));
        assertThat(idsIn(dashboard, "$.topProducts[*].productId")).containsExactly(id(otherBeer));
    }

    // ---- keeping watch ----

    @Test
    void valve_showsAndCountsOnlyTheCitysBeer() throws Exception {
        assertThat(idsIn(send(in(other, get("/api/valve")), adminSession), "$.products[*].productId"))
                .containsExactly(id(otherBeer));

        sendJson(in(other, post("/api/valve/reports")), adminSession, countJson(homeBeer, 3))
                .andExpect(status().isNotFound());
        assertThat(stockOf(homeBeer)).isEqualTo(START_STOCK);
    }

    @Test
    void valve_onATablet_countsTheTabletsCitysBeer() throws Exception {
        sendJson(post("/api/valve/reports").cookie(tabletIn(other)), adminSession, countJson(otherBeer, 17))
                .andExpect(status().isCreated());

        assertThat(stockOf(otherBeer)).isEqualTo(17);
    }

    // ---- helpers ----

    private ResultActions deliver(City city, Product product) throws Exception {
        return sendJson(in(city, post("/api/admin/stock/deliveries")), adminSession,
                "{\"lines\":[{\"productId\":" + product.getId() + ",\"quantity\":" + START_STOCK + "}]}");
    }

    private ResultActions buy(MockHttpServletRequestBuilder request, Product product, long expectedTotalCents) throws Exception {
        return sendJson(request, memberSession, "{\"requestId\":\"" + UUID.randomUUID() + "\",\"expectedTotalCents\":"
                + expectedTotalCents + ",\"lines\":[{\"productId\":" + product.getId() + ",\"quantity\":1}]}");
    }

    private ResultActions saveFavourites(City city, Product... products) throws Exception {
        List<Long> productIds = List.of(products).stream().map(Product::getId).toList();
        return sendJson(in(city, put("/api/me/favourites")), memberSession, "{\"productIds\":" + productIds + "}");
    }

    private static String productJson(String name, Long version) {
        return "{\"name\":\"" + name + "\",\"priceCents\":300,\"lowStockThreshold\":6,\"sortOrder\":1,\"active\":true"
                + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    private static String countJson(Product product, int countedQty) {
        return "{\"stockLines\":[{\"productId\":" + product.getId() + ",\"countedQty\":" + countedQty + "}]}";
    }

    private static MockHttpServletRequestBuilder in(City city, MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
    }

    private Cookie tabletIn(City city) {
        String deviceToken = "product-tablet-" + UUID.randomUUID();
        testData.trustedDevice("Linna tahvel", deviceService.hash(deviceToken), entityManager.find(Member.class, admin.getId()),
                entityManager.find(City.class, city.getId()));
        forget();
        return new Cookie(DeviceService.DEVICE_COOKIE_NAME, deviceToken);
    }

    private static List<Integer> idsIn(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), path);
    }

    private static int id(Product product) {
        return Math.toIntExact(product.getId());
    }

    private int stockOf(Product product) {
        return entityManager.createQuery("select p.stockQty from Product p where p.id = :id", Integer.class)
                .setParameter("id", product.getId()).getSingleResult();
    }

    private List<Purchase> purchasesOfMember() {
        return entityManager.createQuery("select p from Purchase p where p.member.id = :id", Purchase.class)
                .setParameter("id", member.getId()).getResultList();
    }

    private AuditLog lastLogEntry() {
        return entityManager.createQuery("select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(1).getSingleResult();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        ResultActions result = mockMvc.perform(request.with(csrf()).session(session));
        forget();
        return result;
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body), session);
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
