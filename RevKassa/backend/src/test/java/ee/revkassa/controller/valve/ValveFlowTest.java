package ee.revkassa.controller.valve;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditLog;
import ee.revkassa.persistence.cashmovement.CashMovement;
import ee.revkassa.persistence.cashmovement.CashMovementTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.stockmovement.StockMovement;
import ee.revkassa.persistence.valvelevel.ValveLevel;
import ee.revkassa.persistence.valvelevel.ValveLevelRepository;
import ee.revkassa.persistence.valvereport.ValveReport;
import ee.revkassa.service.StockMove;
import ee.revkassa.service.StockService;
import ee.revkassa.service.ValveService;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B47: members of the chosen levels (and admins) keep watch: notes, beer count and cash count, applied at once and
 * logged; on the tablet the PIN session lasts 30 minutes while on the valve page.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class ValveFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestData testData;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private StockService stockService;
    @Autowired
    private ValveLevelRepository valveLevelRepository;
    @Autowired
    private EntityManager entityManager;

    private MockHttpSession pinSession;
    private Long pinMemberId;
    private Long cityId;
    private Product lager;

    // Test members get the first level and city; only that level keeps watch there
    @BeforeEach
    void setUp() throws Exception {
        pinSession = testSessions.pinSession(MemberRoleEnum.MEMBER);
        pinMemberId = memberIdOf(pinSession);
        Member member = entityManager.find(Member.class, pinMemberId);
        cityId = member.getHomeCity().getId();
        valveLevelRepository.deleteByCity(cityId);
        valveLevelRepository.saveAndFlush(new ValveLevel(cityId, member.getLevel().getId()));
        lager = testData.product("Valve Lager", 250, 950, true);
        stockService.move(StockMove.delivery(lager, 20, null, null, member));
        entityManager.flush();
        // The stock is changed with a query: forget the loaded product so it is read again
        entityManager.clear();
    }

    // ---- who may ----

    @Test
    void allowedMember_withPin_seesProductsCashAndReports() throws Exception {
        mockMvc.perform(get("/api/valve").session(pinSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products[?(@.productId == " + lager.getId() + ")].stockQty").value(20))
                .andExpect(jsonPath("$.cashBalanceCents").isNumber())
                .andExpect(jsonPath("$.recentReports").isArray());
        mockMvc.perform(get("/api/me").session(pinSession))
                .andExpect(jsonPath("$.valveAllowed").value(true));
    }

    @Test
    void memberOfAnotherLevel_returns403With161() throws Exception {
        valveLevelRepository.deleteByCity(cityId);

        mockMvc.perform(get("/api/valve").session(pinSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(161));
        mockMvc.perform(get("/api/me").session(pinSession))
                .andExpect(jsonPath("$.valveAllowed").value(false));
        report("{\"note\":\"Kõik korras\"}").andExpect(status().isForbidden());
    }

    @Test
    void admin_alwaysMay_evenWithNoLevelsChosen() throws Exception {
        valveLevelRepository.deleteByCity(cityId);

        mockMvc.perform(get("/api/valve").session(testSessions.pinSession(MemberRoleEnum.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    void withoutSession_returns401() throws Exception {
        mockMvc.perform(get("/api/valve")).andExpect(status().isUnauthorized());
    }

    // ---- reports ----

    @Test
    void report_countsBeerAndCash_atOnce_andIsLogged() throws Exception {
        long boxBefore = boxBalance();

        report("""
                {"note":"Külmik pestud","stockLines":[{"productId":%d,"countedQty":18}],"cashCountedCents":%d}
                """.formatted(lager.getId(), boxBefore + 300))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recentReports[0].note").value("Külmik pestud"))
                .andExpect(jsonPath("$.recentReports[0].productsCounted").value(1))
                .andExpect(jsonPath("$.recentReports[0].cashDifferenceCents").value(300));
        entityManager.clear();

        assertThat(entityManager.find(Product.class, lager.getId()).getStockQty()).isEqualTo(18);
        StockMovement stocktake = entityManager.createQuery("select m from StockMovement m where m.product.id = :id "
                        + "and m.type = ee.revkassa.persistence.stockmovement.StockMovementTypeEnum.STOCKTAKE", StockMovement.class)
                .setParameter("id", lager.getId()).getSingleResult();
        assertThat(stocktake.getQuantityDelta()).isEqualTo(-2);
        assertThat(stocktake.getNote()).isEqualTo("Valve: Külmik pestud");
        assertThat(stocktake.getCreatedBy().getId()).isEqualTo(pinMemberId);
        assertThat(boxBalance()).isEqualTo(boxBefore + 300);
        CashMovement correction = lastCashMovement();
        assertThat(correction.getType()).isEqualTo(CashMovementTypeEnum.CORRECTION);
        assertThat(correction.getCreatedBy().getId()).isEqualTo(pinMemberId);

        ValveReport saved = onlyReportOf(pinMemberId);
        assertThat(saved.getCashExpectedCents()).isEqualTo(boxBefore);
        AuditLog line = entityManager.createQuery("select a from AuditLog a where a.actor.id = :id and a.action = :action",
                        AuditLog.class)
                .setParameter("id", pinMemberId).setParameter("action", AuditActionEnum.VALVE_REPORTED).getSingleResult();
        assertThat(line.getTargetId()).isEqualTo(saved.getId());
        assertThat(line.getDetails()).contains("märkused Külmik pestud", "Valve Lager 20 → 18", "vahe 3,00 €");
    }

    @Test
    void notesOnly_countsNothing() throws Exception {
        long boxBefore = boxBalance();

        report("{\"note\":\"Kõik korras\"}").andExpect(status().isCreated());

        ValveReport saved = onlyReportOf(pinMemberId);
        assertThat(saved.getProductsCounted()).isNull();
        assertThat(saved.getCashCountedCents()).isNull();
        assertThat(boxBalance()).isEqualTo(boxBefore);
    }

    @Test
    void emptyReport_returns400() throws Exception {
        report("{\"note\":\"  \",\"stockLines\":[]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(103));
    }

    @Test
    void productCountedTwice_returns403With125_andSavesNothing() throws Exception {
        report("""
                {"note":"x","stockLines":[{"productId":%1$d,"countedQty":1},{"productId":%1$d,"countedQty":2}]}
                """.formatted(lager.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(125));

        assertThat(reportsOf(pinMemberId)).isEmpty();
    }

    // ---- past reports ----

    @Test
    void pastReport_keepsEveryProductAsItWas() throws Exception {
        Product porter = testData.product("Valve Porter", 300, 950, true);
        Product stout = testData.product("Valve Stout", 300, 950, true);
        Member member = entityManager.find(Member.class, pinMemberId);
        stockService.move(StockMove.delivery(porter, 6, null, null, member));
        stockService.move(StockMove.delivery(stout, 4, null, null, member));
        entityManager.flush();
        entityManager.clear();
        report("""
                {"stockLines":[{"productId":%d,"countedQty":18},{"productId":%d,"countedQty":6}]}
                """.formatted(lager.getId(), porter.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recentReports[0].productsDiffering").value(1));
        entityManager.flush();
        entityManager.clear();

        // Later changes do not reach the report
        Product renamed = entityManager.find(Product.class, lager.getId());
        renamed.setName("Uus nimi");
        renamed.setActive(false);
        stockService.move(StockMove.delivery(renamed, 50, null, null, entityManager.find(Member.class, pinMemberId)));
        entityManager.flush();
        entityManager.clear();

        Long reportId = onlyReportOf(pinMemberId).getId();
        mockMvc.perform(get("/api/valve/reports/" + reportId).session(pinSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report.productsCounted").value(2))
                .andExpect(jsonPath("$.report.productsDiffering").value(1))
                .andExpect(jsonPath(line(lager) + ".name").value("Valve Lager"))
                .andExpect(jsonPath(line(lager) + ".expectedQty").value(20))
                .andExpect(jsonPath(line(lager) + ".countedQty").value(18))
                .andExpect(jsonPath(line(lager) + ".difference").value(-2))
                .andExpect(jsonPath(line(porter) + ".difference").value(0))
                .andExpect(jsonPath(line(stout) + ".expectedQty").value(4))
                .andExpect(jsonPath("$.lines[?(@.productId == " + stout.getId() + " && @.countedQty == null && @.difference == null)]").isNotEmpty());
        mockMvc.perform(get("/api/admin/valve/reports/" + reportId).session(testSessions.adminSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(line(lager) + ".countedQty").value(18));
    }

    @Test
    void productHiddenWhileCounting_isStillInTheReport() throws Exception {
        entityManager.find(Product.class, lager.getId()).setActive(false);
        entityManager.flush();
        report("{\"stockLines\":[{\"productId\":%d,\"countedQty\":19}]}".formatted(lager.getId())).andExpect(status().isCreated());

        mockMvc.perform(get("/api/valve/reports/" + onlyReportOf(pinMemberId).getId()).session(pinSession))
                .andExpect(jsonPath(line(lager) + ".countedQty").value(19));
    }

    @Test
    void pastReport_withoutBeerCount_hasNoLines() throws Exception {
        report("{\"cashCountedCents\":%d}".formatted(boxBalance() + 50)).andExpect(status().isCreated());

        mockMvc.perform(get("/api/valve/reports/" + onlyReportOf(pinMemberId).getId()).session(pinSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines").isEmpty())
                .andExpect(jsonPath("$.report.cashExpectedCents").value(boxBalance() - 50))
                .andExpect(jsonPath("$.report.cashDifferenceCents").value(50));
    }

    @Test
    void member_seesReportsNewestFirst_pageByPage() throws Exception {
        for (int i = 1; i <= ValveService.PAGE_SIZE + 1; i++) {
            report("{\"note\":\"Kanne " + i + "\"}").andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/valve/reports").session(pinSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reports.length()").value(ValveService.PAGE_SIZE))
                .andExpect(jsonPath("$.reports[0].note").value("Kanne " + (ValveService.PAGE_SIZE + 1)))
                .andExpect(jsonPath("$.hasNext").value(true));
        mockMvc.perform(get("/api/valve/reports?page=1").session(pinSession))
                .andExpect(jsonPath("$.reports[0].note").value("Kanne 1"));
        mockMvc.perform(get("/api/valve/reports?page=-1").session(pinSession)).andExpect(status().isBadRequest());
    }

    @Test
    void pastReports_ofMemberWhoMayNotWatch_return403() throws Exception {
        report("{\"note\":\"Kõik korras\"}").andExpect(status().isCreated());
        Long reportId = onlyReportOf(pinMemberId).getId();
        valveLevelRepository.deleteByCity(cityId);

        mockMvc.perform(get("/api/valve/reports").session(pinSession))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(161));
        mockMvc.perform(get("/api/valve/reports/" + reportId).session(pinSession))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(161));
    }

    @Test
    void reportOfAnotherCity_returns404() throws Exception {
        report("{\"note\":\"Kõik korras\"}").andExpect(status().isCreated());
        ValveReport saved = onlyReportOf(pinMemberId);
        City other = new City();
        other.setName("Valve Testlinn");
        other.setActive(true);
        other.setCreatedAt(saved.getCreatedAt());
        entityManager.persist(other);
        saved.setCity(other);
        entityManager.flush();

        mockMvc.perform(get("/api/valve/reports/" + saved.getId()).session(pinSession)).andExpect(status().isNotFound());
    }

    // ---- the PIN session on the valve page ----

    @Test
    void session_pinLastsHalfAnHourOnTheValvePage_thenOneMinuteAgain() throws Exception {
        mockMvc.perform(post("/api/valve/session").with(csrf()).session(pinSession)).andExpect(status().isNoContent());
        assertThat(pinSession.getMaxInactiveInterval()).isEqualTo(30 * 60);

        mockMvc.perform(delete("/api/valve/session").with(csrf()).session(pinSession)).andExpect(status().isNoContent());
        assertThat(pinSession.getMaxInactiveInterval()).isEqualTo(60);
    }

    @Test
    void session_notAllowed_staysOneMinute() throws Exception {
        valveLevelRepository.deleteByCity(cityId);

        mockMvc.perform(post("/api/valve/session").with(csrf()).session(pinSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(161));
        assertThat(pinSession.getMaxInactiveInterval()).isEqualTo(60);
    }

    @Test
    void session_passwordSessionStaysHalfAnHour() throws Exception {
        MockHttpSession adminSession = testSessions.adminSession();

        mockMvc.perform(delete("/api/valve/session").with(csrf()).session(adminSession)).andExpect(status().isNoContent());
        assertThat(adminSession.getMaxInactiveInterval()).isEqualTo(30 * 60);
    }

    // ---- admin ----

    @Test
    void admin_choosesLevels_andItIsLogged() throws Exception {
        MembershipLevel level = entityManager.find(Member.class, pinMemberId).getLevel();
        Member admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        MockHttpSession adminSession = testSessions.passwordSession(admin);

        mockMvc.perform(put("/api/admin/valve/levels").with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"levelIds\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.levelId == " + level.getId() + ")].allowed").value(false));
        mockMvc.perform(get("/api/valve").session(pinSession)).andExpect(status().isForbidden());

        mockMvc.perform(put("/api/admin/valve/levels").with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"levelIds\":[" + level.getId() + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.levelId == " + level.getId() + ")].allowed").value(true));
        mockMvc.perform(get("/api/valve").session(pinSession)).andExpect(status().isOk());

        List<AuditLog> lines = entityManager.createQuery("select a from AuditLog a where a.actor.id = :id "
                        + "and a.action = :action order by a.id", AuditLog.class)
                .setParameter("id", admin.getId()).setParameter("action", AuditActionEnum.VALVE_LEVELS_SAVED).getResultList();
        assertThat(lines).extracting(AuditLog::getDetails)
                .containsExactly("tasemed ainult adminid", "tasemed " + level.getName());
    }

    @Test
    void admin_unknownLevel_returns404() throws Exception {
        mockMvc.perform(put("/api/admin/valve/levels").with(csrf()).session(testSessions.adminSession())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"levelIds\":[999999999]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void admin_seesReportsNewestFirst() throws Exception {
        report("{\"note\":\"Esimene\"}").andExpect(status().isCreated());
        report("{\"note\":\"Teine\"}").andExpect(status().isCreated());

        mockMvc.perform(get("/api/admin/valve/reports").session(testSessions.adminSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reports[0].note").value("Teine"))
                .andExpect(jsonPath("$.reports[1].note").value("Esimene"))
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    void adminEndpoints_byMemberOrAdminWithPin_return403() throws Exception {
        mockMvc.perform(get("/api/admin/valve/levels").session(pinSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/valve/reports/1").session(pinSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/valve/reports").session(testSessions.pinSession(MemberRoleEnum.ADMIN)))
                .andExpect(status().isForbidden());
    }

    // ---- helpers ----

    private ResultActions report(String body) throws Exception {
        return mockMvc.perform(post("/api/valve/reports").with(csrf()).session(pinSession)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String line(Product product) {
        return "$.lines[?(@.productId == " + product.getId() + ")]";
    }

    private Long memberIdOf(MockHttpSession session) throws Exception {
        String body = mockMvc.perform(get("/api/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.memberId")).longValue();
    }

    private long boxBalance() {
        return entityManager.createQuery("select coalesce(sum(c.amountCents), 0) from CashMovement c where c.city.id = :cityId", Long.class)
                .setParameter("cityId", cityId)
                .getSingleResult();
    }

    private CashMovement lastCashMovement() {
        return entityManager.createQuery("select c from CashMovement c order by c.id desc", CashMovement.class)
                .setMaxResults(1).getSingleResult();
    }

    private ValveReport onlyReportOf(Long memberId) {
        List<ValveReport> reports = reportsOf(memberId);
        assertThat(reports).hasSize(1);
        return reports.getFirst();
    }

    private List<ValveReport> reportsOf(Long memberId) {
        return entityManager.createQuery("select r from ValveReport r where r.member.id = :id", ValveReport.class)
                .setParameter("id", memberId).getResultList();
    }
}
