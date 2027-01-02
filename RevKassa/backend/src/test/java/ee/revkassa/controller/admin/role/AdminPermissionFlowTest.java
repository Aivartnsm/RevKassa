package ee.revkassa.controller.admin.role;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.infrastructure.security.AdminOnly;
import ee.revkassa.infrastructure.security.AdminPermissionInterceptor;
import ee.revkassa.infrastructure.security.AdminRecordCities;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.infrastructure.security.PinService;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.persistence.valvereport.ValveReport;
import ee.revkassa.service.AccountService;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B55: what a member's roles open on the admin pages: the page, VIEW or EDIT, and the city, also when a request names
 * only a record. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminPermissionFlowTest {

    private static final int NO_ACCESS = 118;
    private static final int PERMISSION_DENIED = 167;
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{(\\w+)}");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private DeviceService deviceService;
    @Autowired
    private PinService pinService;
    @Autowired
    private AdminRecordCities adminRecordCities;
    @Autowired
    private AccountService accountService;
    @Autowired
    private Clock clock;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    private MockHttpSession adminSession;
    private Member member;
    private MockHttpSession session;
    private City home;
    private City other;

    // home is the first city: a request without cityId means it
    @BeforeEach
    void createTwoCitiesAndAMember() throws Exception {
        adminSession = testSessions.adminSession();
        member = testSessions.createMember(MemberRoleEnum.MEMBER);
        session = testSessions.passwordSession(member);
        home = member.getHomeCity();
        String json = bodyOf(sendJson(post("/api/admin/cities"), adminSession, "{\"name\":\"Teine " + UUID.randomUUID() + "\"}")
                .andExpect(status().isCreated()));
        other = entityManager.find(City.class, ((Number) JsonPath.read(json, "$.cityId")).longValue());
        forget();
    }

    // ---- every endpoint ----

    @Test
    void everyAdminEndpoint_saysWhoMayUseIt_andWhoseCityItsRecordIsIn() {
        adminEndpoints().forEach((path, handler) -> {
            assertThat(isMarked(handler)).as("annotation on " + handler).isTrue();
            if (AdminPermissionInterceptor.findRule(handler).isPresent()) {
                assertThat(pathVariables(path)).as("path variables of " + path)
                        .allMatch(name -> adminRecordCities.hasCity(name) || AdminRecordCities.WITHOUT_CITY.contains(name));
            }
        });
    }

    @Test
    void roleForOnePage_opensNoOtherPage() throws Exception {
        giveRole(null, AdminPageEnum.DASHBOARD, PermissionLevelEnum.EDIT);
        int refused = 0;
        for (Endpoint endpoint : endpoints()) {
            if (endpoint.path().equals("/api/admin/dashboard") || endpoint.is("GET", "/api/admin/cities")) {
                continue;
            }
            assertDenied(send(endpoint.request(), session));
            refused++;
        }
        assertThat(refused).isGreaterThan(60);
    }

    @Test
    void viewOfEveryPage_changesNothing() throws Exception {
        giveEveryPage(null, PermissionLevelEnum.VIEW);
        for (Endpoint endpoint : endpoints()) {
            if (endpoint.method() != HttpMethod.GET) {
                assertDenied(send(endpoint.request(), session));
            }
        }
    }

    // ---- page, level and city ----

    @Test
    void view_readsButCannotChange_andEditCanDoBoth() throws Exception {
        giveRole(other, AdminPageEnum.CASH, PermissionLevelEnum.VIEW);
        send(in(other, get("/api/admin/cash")), session).andExpect(status().isOk());
        assertDenied(deposit(other));

        giveRole(other, AdminPageEnum.CASH, PermissionLevelEnum.EDIT);
        deposit(other).andExpect(status().isOk());
        send(in(other, get("/api/admin/cash")), session).andExpect(status().isOk());
    }

    @Test
    void anotherCity_isRefused_alsoWhenLeftOutOrUnknown() throws Exception {
        giveRole(other, AdminPageEnum.CASH, PermissionLevelEnum.EDIT);

        assertDenied(send(in(home, get("/api/admin/cash")), session));
        assertDenied(deposit(home));
        assertDenied(send(get("/api/admin/cash"), session));
        assertDenied(send(get("/api/admin/cash").param("cityId", String.valueOf(Long.MAX_VALUE)), session));
    }

    // The check must read the number exactly as the controller does
    @Test
    void cityIdWrittenInAnotherWay_isNoWayAround() throws Exception {
        giveRole(other, AdminPageEnum.CASH, PermissionLevelEnum.EDIT);

        assertDenied(send(get("/api/admin/cash").param("cityId", "0x" + Long.toHexString(home.getId())), session));
        assertDenied(send(get("/api/admin/cash").param("cityId", ""), session));
        assertDenied(send(get("/api/admin/cash").param("cityId", home.getId().toString(), other.getId().toString()), session));
        send(get("/api/admin/cash").param("cityId", "abc"), session).andExpect(status().isBadRequest());
    }

    @Test
    void roleForEveryCity_opensAllOfThem_andUnknownCityIs404() throws Exception {
        giveRole(null, AdminPageEnum.CASH, PermissionLevelEnum.VIEW);

        send(get("/api/admin/cash"), session).andExpect(status().isOk());
        send(in(other, get("/api/admin/cash")), session).andExpect(status().isOk());
        send(get("/api/admin/cash").param("cityId", String.valueOf(Long.MAX_VALUE)), session).andExpect(status().isNotFound());
    }

    @Test
    void rolesAddUp_butDoNotMix() throws Exception {
        giveRole(home, AdminPageEnum.CASH, PermissionLevelEnum.VIEW);
        giveRole(other, AdminPageEnum.PAYMENTS, PermissionLevelEnum.EDIT);

        send(in(home, get("/api/admin/cash")), session).andExpect(status().isOk());
        send(in(other, get("/api/admin/payments")), session).andExpect(status().isOk());
        assertDenied(send(in(other, get("/api/admin/cash")), session));
        assertDenied(deposit(home));
        assertDenied(send(in(home, get("/api/admin/payments")), session));
    }

    // ---- records named by id ----

    @Test
    void recordOfAnotherCity_isRefused_whateverCityTheRequestClaims() throws Exception {
        giveEveryPage(other, PermissionLevelEnum.EDIT);

        for (MockHttpServletRequestBuilder request : requestsForRecordsIn(home)) {
            assertDenied(sendJson(in(other, request), session, "{}"));
        }
    }

    @Test
    void recordOfOwnCity_isOpen_withoutNamingTheCity() throws Exception {
        giveEveryPage(home, PermissionLevelEnum.EDIT);

        // {} is not valid for all of them: past the check, whatever the controller then says
        for (MockHttpServletRequestBuilder request : requestsForRecordsIn(home)) {
            String body = bodyOf(sendJson(request, session, "{}"));
            assertThat(body).doesNotContain("\"errorCode\":" + PERMISSION_DENIED);
        }
    }

    @Test
    void unknownRecord_is404WithTheRight_and403WithoutIt() throws Exception {
        giveRole(other, AdminPageEnum.EVENTS, PermissionLevelEnum.VIEW);

        send(get("/api/admin/events/" + Long.MAX_VALUE), session).andExpect(status().isNotFound());
        assertDenied(send(post("/api/admin/payments/" + Long.MAX_VALUE + "/confirm"), session));
        send(get("/api/admin/events/abc"), session).andExpect(status().isBadRequest());
    }

    // ---- who gets in at all ----

    @Test
    void memberWithoutRoles_andRoleHolderWithPin_returnNoAccess() throws Exception {
        send(get("/api/admin/dashboard"), session)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(NO_ACCESS));

        giveEveryPage(null, PermissionLevelEnum.EDIT);
        MockHttpSession pinSession = pinSessionOfMember();
        send(in(home, get("/api/admin/dashboard")), pinSession)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(NO_ACCESS));
        send(get("/api/me"), pinSession).andExpect(jsonPath("$.permissions").isEmpty());
    }

    @Test
    void roleTakenAway_appliesToTheOpenSessionAtOnce() throws Exception {
        Role role = giveRole(home, AdminPageEnum.CASH, PermissionLevelEnum.EDIT);
        send(in(home, get("/api/admin/cash")), session).andExpect(status().isOk());

        send(delete("/api/admin/roles/" + role.getId()), adminSession).andExpect(status().isNoContent());

        send(in(home, get("/api/admin/cash")), session)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(NO_ACCESS));
    }

    @Test
    void admin_reachesEveryEndpointInEveryCityWithoutRoles() throws Exception {
        for (Endpoint endpoint : endpoints()) {
            if (endpoint.method() == HttpMethod.GET) {
                String body = bodyOf(send(in(other, get(PATH_VARIABLE.matcher(endpoint.path()).replaceAll("1"))), adminSession));
                assertThat(body).as(endpoint.path()).doesNotContain("\"errorCode\":" + PERMISSION_DENIED)
                        .doesNotContain("\"errorCode\":" + NO_ACCESS);
            }
        }
        for (MockHttpServletRequestBuilder request : requestsForRecordsIn(other)) {
            assertThat(bodyOf(sendJson(request, adminSession, "{}"))).doesNotContain("\"errorCode\":" + PERMISSION_DENIED);
        }
    }

    // ---- what only ADMIN may do ----

    @ParameterizedTest
    @CsvSource({"POST,/api/admin/roles", "GET,/api/admin/roles", "PUT,/api/admin/organisation", "POST,/api/admin/cities",
            "PUT,/api/admin/cities/1", "GET,/api/admin/import",
            "GET,/api/admin/import/checks", "GET,/api/admin/import/bar-months?month=2026-12"})
    void everyRight_stillDoesNotOpenAdminOnly(String method, String path) throws Exception {
        giveEveryPage(null, PermissionLevelEnum.EDIT);

        assertDenied(sendJson(request(HttpMethod.valueOf(method), path), session, "{}"));
    }

    // B65: the treasurer keeps the list of statuses; the right in any one city is enough, as for the members
    @Test
    void memberManager_changesLevels_butAViewerDoesNot() throws Exception {
        giveRole(other, AdminPageEnum.MEMBERS, PermissionLevelEnum.EDIT);

        String created = bodyOf(sendJson(post("/api/admin/levels"), session, "{\"name\":\"Tase " + UUID.randomUUID() + "\"}").andExpect(status().isCreated()));
        send(delete("/api/admin/levels/" + JsonPath.<Integer>read(created, "$.levelId")), session).andExpect(status().isNoContent());

        Member viewer = testSessions.createMember(MemberRoleEnum.MEMBER);
        giveRole(viewer, null, AdminPageEnum.MEMBERS, PermissionLevelEnum.VIEW);
        giveRole(viewer, null, AdminPageEnum.FEES, PermissionLevelEnum.EDIT);
        MockHttpSession viewerSession = testSessions.passwordSession(viewer);
        assertDenied(sendJson(post("/api/admin/levels"), viewerSession, "{\"name\":\"Kuri tase\"}"));
        assertDenied(send(delete("/api/admin/levels/1"), viewerSession));
    }

    @Test
    void memberManager_cannotGiveRolesOrAdminRights() throws Exception {
        giveRole(null, AdminPageEnum.MEMBERS, PermissionLevelEnum.EDIT);
        Member plain = testSessions.createMember(MemberRoleEnum.MEMBER);
        forget();

        assertDenied(sendJson(put("/api/admin/members/" + member.getId() + "/roles"), session, "{\"roleIds\":[]}"));
        assertDenied(updateMember(plain, "ADMIN", plain.getEmail()));
        assertDenied(sendJson(post("/api/admin/members"), session,
                "{\"displayName\":\"Uus admin\",\"email\":\"uus-" + UUID.randomUUID() + "@example.org\",\"role\":\"ADMIN\"}"));
        assertThat(entityManager.find(Member.class, plain.getId()).getRole()).isEqualTo(MemberRoleEnum.MEMBER);
    }

    // A changed email plus "forgot password" would be a way into the account and its rights
    @Test
    void memberManager_cannotTouchAccountsWithAdminRights_butCanEditOthers() throws Exception {
        giveRole(null, AdminPageEnum.MEMBERS, PermissionLevelEnum.EDIT);
        Member admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        giveRole(treasurer, home, AdminPageEnum.PAYMENTS, PermissionLevelEnum.EDIT);
        Member plain = testSessions.createMember(MemberRoleEnum.MEMBER);
        forget();

        for (Member protectedMember : List.of(admin, treasurer, member)) {
            assertDenied(updateMember(protectedMember, protectedMember.getRole().name(), "kuri-" + UUID.randomUUID() + "@example.org"));
            assertDenied(send(post("/api/admin/members/" + protectedMember.getId() + "/pin"), session));
            assertDenied(send(post("/api/admin/members/" + protectedMember.getId() + "/invite"), session));
            assertThat(entityManager.find(Member.class, protectedMember.getId()).getEmail()).isEqualTo(protectedMember.getEmail());
        }
        updateMember(plain, "MEMBER", plain.getEmail()).andExpect(status().isOk());
        send(post("/api/admin/members/" + plain.getId() + "/pin"), session).andExpect(status().isOk());
    }

    @Test
    void paymentsEditor_seesTheIbanButCannotChangeIt() throws Exception {
        giveRole(other, AdminPageEnum.PAYMENTS, PermissionLevelEnum.EDIT);

        send(in(other, get("/api/admin/organisation")), session).andExpect(status().isOk());
        assertDenied(sendJson(in(other, put("/api/admin/organisation")), session,
                "{\"name\":\"Kuri\",\"iban\":\"EE382200221020145685\",\"version\":0}"));
    }

    // ---- data of several pages or cities ----

    @Test
    void lists_areOpenToThePagesThatShowThem() throws Exception {
        giveRole(other, AdminPageEnum.DELIVERY, PermissionLevelEnum.EDIT);
        send(in(other, get("/api/admin/products")), session).andExpect(status().isOk());
        assertDenied(sendJson(in(other, post("/api/admin/products")), session, "{}"));
        send(get("/api/admin/cities"), session).andExpect(status().isOk());

        giveRole(other, AdminPageEnum.PAYMENTS, PermissionLevelEnum.VIEW);
        send(in(other, get("/api/admin/members")), session).andExpect(status().isOk());
        giveRole(home, AdminPageEnum.CLAIMS, PermissionLevelEnum.VIEW);
        send(in(home, get("/api/admin/members")), session).andExpect(status().isOk());
        assertDenied(send(get("/api/admin/members/" + member.getId() + "/purchases").param("cityId", other.getId().toString()), session));
    }

    @Test
    void sharedPictures_openWithTheRightInAnyCity() throws Exception {
        giveRole(other, AdminPageEnum.PRODUCTS, PermissionLevelEnum.EDIT);

        send(get("/api/admin/image-library"), session).andExpect(status().isOk());
        assertDenied(send(delete("/api/admin/image-library/1"), session));
    }

    @Test
    void logs_ofOneCityShowOnlyThatCity_andAllNeedARoleForEveryCity() throws Exception {
        deposit(home, adminSession).andExpect(status().isOk());
        deposit(other, adminSession).andExpect(status().isOk());
        giveRole(other, AdminPageEnum.LOGS, PermissionLevelEnum.VIEW);

        List<String> actions = JsonPath.read(bodyOf(send(in(other, get("/api/admin/logs")), session).andExpect(status().isOk())),
                "$.entries[*].action");
        assertThat(actions).containsExactly("CASH_DEPOSITED", "CITY_CREATED");
        assertDenied(send(get("/api/admin/logs"), session));
        assertDenied(send(in(home, get("/api/admin/logs")), session));

        giveRole(null, AdminPageEnum.LOGS, PermissionLevelEnum.VIEW);
        send(get("/api/admin/logs"), session).andExpect(status().isOk());
        send(get("/api/admin/logs").param("cityId", String.valueOf(Long.MAX_VALUE)), session).andExpect(status().isNotFound());
    }

    @Test
    void memberPurchases_areLimitedToTheCity() throws Exception {
        buy(home);
        buy(other);
        String path = "/api/admin/members/" + member.getId() + "/purchases";
        giveRole(other, AdminPageEnum.MEMBERS, PermissionLevelEnum.VIEW);

        send(in(other, get(path)), session).andExpect(status().isOk()).andExpect(jsonPath("$.purchases.length()").value(1));
        assertDenied(send(get(path), session));
        send(get(path), adminSession).andExpect(jsonPath("$.purchases.length()").value(2));
        send(get(path).param("cityId", String.valueOf(Long.MAX_VALUE)), adminSession).andExpect(status().isNotFound());
    }

    // ---- what the session says ----

    @Test
    void sessionPermissions_listCitiesPerPageAndLevel() throws Exception {
        giveRole(null, AdminPageEnum.CASH, PermissionLevelEnum.VIEW);
        giveRole(other, AdminPageEnum.CASH, PermissionLevelEnum.EDIT);
        giveRole(other, AdminPageEnum.PAYMENTS, PermissionLevelEnum.VIEW);

        String json = bodyOf(send(get("/api/me"), session));

        List<String> lines = JsonPath.<List<Map<String, Object>>>read(json, "$.permissions[*]").stream()
                .map(line -> line.get("page") + " " + line.get("level") + " " + line.get("allCities")).toList();
        assertThat(lines).containsExactly("PAYMENTS VIEW false", "CASH VIEW true", "CASH EDIT false");
        List<Integer> viewCities = JsonPath.read(json, "$.permissions[1].cityIds");
        assertThat(viewCities).contains(home.getId().intValue(), other.getId().intValue());
        List<Integer> editCities = JsonPath.read(json, "$.permissions[2].cityIds");
        assertThat(editCities).containsExactly(other.getId().intValue());
    }

    @Test
    void sessionPermissions_ofAdminAreEverything_andOfAMemberNothing() throws Exception {
        send(get("/api/me"), adminSession)
                .andExpect(jsonPath("$.permissions.length()").value(AdminPageEnum.values().length * PermissionLevelEnum.values().length))
                .andExpect(jsonPath("$.permissions[0].allCities").value(true));
        send(get("/api/me"), session).andExpect(jsonPath("$.permissions").isEmpty());
    }

    // ---- helpers ----

    private record Endpoint(HttpMethod method, String path, MediaType contentType) {
        // Record 1 of every kind; a picture upload is found only with its own content type
        MockHttpServletRequestBuilder request() {
            return MockMvcRequestBuilders.request(method, PATH_VARIABLE.matcher(path).replaceAll("1"))
                    .contentType(contentType).content("{}");
        }

        boolean is(String otherMethod, String otherPath) {
            return method.matches(otherMethod) && path.equals(otherPath);
        }
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        handlerMapping.getHandlerMethods().forEach((info, handler) -> info.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/admin"))
                .forEach(path -> info.getMethodsCondition().getMethods()
                        .forEach(method -> endpoints.add(new Endpoint(method.asHttpMethod(), path, info.getConsumesCondition()
                                .getConsumableMediaTypes().stream().findFirst().orElse(MediaType.APPLICATION_JSON))))));
        return endpoints;
    }

    private Map<String, HandlerMethod> adminEndpoints() {
        Map<String, HandlerMethod> handlers = new HashMap<>();
        handlerMapping.getHandlerMethods().forEach((info, handler) -> info.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/admin"))
                .forEach(path -> handlers.put(path + " " + info.getMethodsCondition(), handler)));
        assertThat(handlers).hasSizeGreaterThan(60);
        return handlers;
    }

    private static boolean isMarked(HandlerMethod handler) {
        return handler.hasMethodAnnotation(AdminOnly.class) || handler.hasMethodAnnotation(RequiresPermission.class)
                || handler.getBeanType().isAnnotationPresent(AdminOnly.class)
                || handler.getBeanType().isAnnotationPresent(RequiresPermission.class);
    }

    private static List<String> pathVariables(String path) {
        return PATH_VARIABLE.matcher(path).results().map((MatchResult match) -> match.group(1)).toList();
    }

    // One request for every kind of record that belongs to a city
    private List<MockHttpServletRequestBuilder> requestsForRecordsIn(City city) throws Exception {
        long eventId = idFrom(sendJson(in(city, post("/api/admin/events")), adminSession, "{\"name\":\"Pidu\",\"startsAt\":\""
                + OffsetDateTime.now(clock).plusDays(1) + "\"}"), "$.eventId");
        long paymentId = reportedPaymentIn(city);
        long productId = testData.product("Õiguste õlu", 300, 900, true, entityManager.find(City.class, city.getId())).getId();
        long deviceId = testData.trustedDevice("Tahvel", deviceService.hash(UUID.randomUUID().toString()),
                entityManager.find(Member.class, member.getId()), entityManager.find(City.class, city.getId())).getId();
        long chargeId = chargeIn(city);
        long invoiceId = invoiceIn(city);
        long claimId = idFrom(sendJson(in(city, post("/api/admin/claims")), adminSession, "{\"claims\":[{\"memberId\":" + member.getId()
                + ",\"amountCents\":500,\"description\":\"Rent\",\"claimDate\":\"2026-12-01\"}]}"), "$.claimIds[0]");
        long receiptId = idFrom(sendJson(in(city, post("/api/admin/receipts")), adminSession,
                "{\"receipts\":[{\"amountCents\":500,\"receiptDate\":\"2026-12-01\"}]}"), "$.receiptIds[0]");
        long reportId = valveReportIn(city);
        forget();
        return List.of(get("/api/admin/events/" + eventId), put("/api/admin/events/" + eventId),
                post("/api/admin/events/" + eventId + "/publish"), get("/api/admin/events/" + eventId + "/budget-lines"),
                post("/api/admin/events/" + eventId + "/participants"),
                post("/api/admin/payments/" + paymentId + "/confirm"), put("/api/admin/products/" + productId),
                delete("/api/admin/products/" + productId + "/image"), post("/api/admin/devices/" + deviceId + "/revoke"),
                post("/api/admin/fees/charges/" + chargeId + "/waive"), post("/api/admin/invoices/" + invoiceId + "/resend"),
                put("/api/admin/claims/" + claimId), delete("/api/admin/claims/" + claimId).param("version", "0"),
                put("/api/admin/receipts/" + receiptId), delete("/api/admin/receipts/" + receiptId).param("version", "0"),
                get("/api/admin/valve/reports/" + reportId));
    }

    private long reportedPaymentIn(City city) throws Exception {
        setIban(city, "EE382200221020145685");
        return idFrom(sendJson(in(city, post("/api/payments")), session, "{\"amountCents\":1200}"), "$.paymentId");
    }

    private long valveReportIn(City city) {
        ValveReport report = new ValveReport();
        report.setMember(entityManager.find(Member.class, member.getId()));
        report.setCity(entityManager.find(City.class, city.getId()));
        report.setNote("Kõik korras");
        report.setCreatedAt(OffsetDateTime.now(clock));
        entityManager.persist(report);
        return report.getId();
    }

    private long chargeIn(City city) throws Exception {
        return TestData.oldFee(entityManager, accountService, memberIn(city).getId(), YearMonth.now(clock), 700).getId();
    }

    private long invoiceIn(City city) throws Exception {
        Member debtor = memberIn(city);
        sendJson(in(city, post("/api/admin/members/" + debtor.getId() + "/adjustments")), adminSession,
                "{\"amountCents\":-900,\"note\":\"võlg\"}").andExpect(status().isCreated());
        return idFrom(sendJson(in(city, post("/api/admin/invoices")), adminSession,
                "{\"memberIds\":[" + debtor.getId() + "]}"), "$[0].invoice.invoiceId");
    }

    private Member memberIn(City city) {
        Member created = testSessions.createMember(MemberRoleEnum.MEMBER);
        created.setHomeCity(entityManager.find(City.class, city.getId()));
        forget();
        return created;
    }

    private static long idFrom(ResultActions result, String path) throws Exception {
        return ((Number) JsonPath.read(bodyOf(result.andExpect(status().is2xxSuccessful())), path)).longValue();
    }

    private void buy(City city) throws Exception {
        Long productId = testData.product("Ostu õlu", 300, 900, true, entityManager.find(City.class, city.getId())).getId();
        forget();
        sendJson(in(city, post("/api/purchases")), session, "{\"requestId\":\"" + UUID.randomUUID()
                + "\",\"expectedTotalCents\":300,\"lines\":[{\"productId\":" + productId + ",\"quantity\":1}]}")
                .andExpect(status().isCreated());
    }

    private Role giveRole(City city, AdminPageEnum page, PermissionLevelEnum level) {
        return giveRole(member, city, page, level);
    }

    private Role giveRole(Member holder, City city, AdminPageEnum page, PermissionLevelEnum level) {
        return giveRole(holder, city, Map.of(page, level));
    }

    private void giveEveryPage(City city, PermissionLevelEnum level) {
        Map<AdminPageEnum, PermissionLevelEnum> permissions = new EnumMap<>(AdminPageEnum.class);
        for (AdminPageEnum page : AdminPageEnum.values()) {
            permissions.put(page, level);
        }
        giveRole(member, city, permissions);
    }

    private Role giveRole(Member holder, City city, Map<AdminPageEnum, PermissionLevelEnum> permissions) {
        Role role = new Role();
        role.setName("Roll " + UUID.randomUUID());
        role.setCity(city == null ? null : entityManager.find(City.class, city.getId()));
        role.getPermissions().putAll(permissions);
        role.setCreatedAt(OffsetDateTime.now(clock));
        entityManager.persist(role);
        entityManager.persist(new MemberRole(holder.getId(), role.getId()));
        forget();
        return role;
    }

    private MockHttpSession pinSessionOfMember() throws Exception {
        String pin = pinService.generateUniquePin();
        Member found = entityManager.find(Member.class, member.getId());
        found.setPinHmac(pinService.hash(pin));
        String deviceToken = "permission-tablet-" + UUID.randomUUID();
        testData.trustedDevice("Tahvel", deviceService.hash(deviceToken), found);
        forget();
        return (MockHttpSession) mockMvc.perform(post("/api/auth/pin").with(csrf())
                        .cookie(new Cookie(DeviceService.DEVICE_COOKIE_NAME, deviceToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\":\"" + pin + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions").isEmpty())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions deposit(City city) throws Exception {
        return deposit(city, session);
    }

    private ResultActions deposit(City city, MockHttpSession by) throws Exception {
        return sendJson(in(city, post("/api/admin/cash/movements")), by,
                "{\"action\":\"DEPOSIT\",\"amountCents\":500,\"note\":\"Test\"}");
    }

    private ResultActions updateMember(Member target, String role, String email) throws Exception {
        Member saved = entityManager.find(Member.class, target.getId());
        return sendJson(put("/api/admin/members/" + target.getId()), session, "{\"email\":\"" + email
                + "\",\"displayName\":\"" + saved.getDisplayName() + "\",\"role\":\"" + role + "\",\"active\":true,\"levelId\":"
                + saved.getLevel().getId() + ",\"version\":" + saved.getVersion() + "}");
    }

    private static void assertDenied(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(PERMISSION_DENIED));
    }

    private void setIban(City city, String iban) {
        entityManager.createQuery("update Organisation o set o.name = 'Ühing', o.iban = :iban where o.city.id = :id")
                .setParameter("iban", iban).setParameter("id", city.getId()).executeUpdate();
        forget();
    }

    private static MockHttpServletRequestBuilder in(City city, MockHttpServletRequestBuilder request) {
        return request.param("cityId", String.valueOf(city.getId()));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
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
