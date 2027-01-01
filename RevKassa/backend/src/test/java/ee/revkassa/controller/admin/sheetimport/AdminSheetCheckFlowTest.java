package ee.revkassa.controller.admin.sheetimport;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.purchase.PaymentMethodEnum;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.purchase.PurchaseStatusEnum;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
import ee.revkassa.service.AccountPosting;
import ee.revkassa.service.AccountService;
import ee.revkassa.service.ClaimData;
import ee.revkassa.service.ClaimService;
import ee.revkassa.service.ReceiptData;
import ee.revkassa.service.ReceiptService;
import ee.revkassa.testdata.FakeMailer;
import ee.revkassa.testdata.SheetFile;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static ee.revkassa.testdata.SheetFile.ANU;
import static ee.revkassa.testdata.SheetFile.KAI;
import static ee.revkassa.testdata.SheetFile.UKU;
import static ee.revkassa.testdata.SheetFile.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B66: a newer sheet beside the app. Every test starts right after the import of the made-up SheetFile, in an app that had
 * no claims, receipts or purchases before it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminSheetCheckFlowTest {

    private static final String IMPORT = "/api/admin/import";
    private static final String CHECKS = "/api/admin/import/checks";
    private static final String TAKE_OVER = "/api/admin/import/take-over";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private TestData testData;
    @Autowired
    private ClaimService claimService;
    @Autowired
    private ReceiptService receiptService;
    @Autowired
    private AccountService accountService;
    @Autowired
    private ClaimRepository claimRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;
    private City tartu;
    private City tallinn;

    @BeforeEach
    void importFirst() throws Exception {
        entityManager.createNativeQuery("""
                delete from sheet_check; delete from sheet_import; delete from account_entry; delete from member_balance;
                update event_participant set claim_id = null; delete from claim;
                delete from receipt; update purchase set status = 'REVERSED', reversed_at = now() where status = 'COMPLETED'""").executeUpdate();
        tartu = cityNamed("Tartu");
        tallinn = cityNamed("Tallinn");
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        assertError(check(new SheetFile().toBytes()), 403, 179);
        byte[] file = new SheetFile().toBytes();
        String hash = JsonPath.read(bodyOf(send(multipart(IMPORT + "/preview").file(part(file)).session(adminSession))), "$.fileHash");
        sendFile(IMPORT, file, "{\"fileHash\":\"" + hash + "\",\"members\":[]}").andExpect(status().isCreated());
    }

    // ---- comparing ----

    @Test
    void sameFile_matches_andTheComparisonIsKept() throws Exception {
        String json = checked(new SheetFile());

        assertThat(counts(json)).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 0");
        assertThat(JsonPath.<Boolean>read(json, "$.canTakeOver")).isTrue();
        send(get(CHECKS).session(adminSession)).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].differenceCount").value(0))
                .andExpect(jsonPath("$[0].checkedBy").value(admin.getDisplayName()));
    }

    @Test
    void everyKindOfDifference_isShown_andNothingIsChanged() throws Exception {
        addReceipt(imported(KAI), 300);
        long claimsBefore = claimRepository.count();

        String json = checked(newerFile());

        assertThat(counts(json)).isEqualTo("sheet 2, app 2, changed 1, order 0, balance 3, month 1, bar 0");
        assertThat(rows(json, "onlyInSheet")).containsExactly("CLAIM 9 null Kask, Anu B65 1200 Reis Tartu", "CLAIM 10 null Kask, Anu B65 1200 Reis Tartu");
        assertThat(JsonPath.<List<String>>read(json, "$.onlyInApp[*].app.name")).containsExactly(UNKNOWN, KAI);
        assertThat(JsonPath.<Integer>read(json, "$.changed[0].sheet.amountCents")).isEqualTo(2100);
        assertThat(JsonPath.<Integer>read(json, "$.changed[0].app.amountCents")).isEqualTo(2000);
        assertThat(JsonPath.<List<Map<String, Object>>>read(json, "$.balances")).extracting(balance -> balance.get("name") + " " + balance.get("sheetCents")
                + " " + balance.get("appCents")).containsExactly(ANU + " 3500 1000", KAI + " 0 -300", UNKNOWN + " 0 700");
        // Kai's receipt is of December
        assertThat(JsonPath.<List<String>>read(json, "$.months[*].month")).containsExactly("2026-12");
        assertThat(JsonPath.<List<Integer>>read(json, "$.months[*].appReceivedCents")).containsExactly(300);
        assertThat(claimRepository.count()).isEqualTo(claimsBefore);
    }

    @Test
    void barRow_isComparedWithTheBar_andNeverTaken() throws Exception {
        purchase(imported(ANU), tartu, 450, "2026-12-31T20:00:00+02:00");
        purchase(imported(ANU), tallinn, 50, "2026-12-05T20:00:00+02:00");
        // Already January in Tallinn
        purchase(imported(ANU), tartu, 900, "2026-12-31T22:30:00Z");

        String matching = checked(claim(new SheetFile(), 9, ANU, 5, "Baar 12-2026", LocalDate.of(2026, 12, 31)));
        String differing = checked(claim(new SheetFile(), 9, ANU, 6, "baar 12-2026", LocalDate.of(2026, 12, 31)));

        assertThat(counts(matching)).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 0");
        assertThat(counts(differing)).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 1");
        assertThat(JsonPath.<Integer>read(differing, "$.barMonths[0].sheetCents")).isEqualTo(600);
        assertThat(JsonPath.<Integer>read(differing, "$.barMonths[0].appCents")).isEqualTo(500);
        send(get(IMPORT + "/bar-months").param("month", "2026-12").session(adminSession)).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].registerName").value(ANU)).andExpect(jsonPath("$[0].amountCents").value(500));
        assertError(send(get(IMPORT + "/bar-months").session(adminSession)), 400, 104);
    }

    @Test
    void unknownName_isShown_butCannotBeTaken() throws Exception {
        SheetFile file = claim(new SheetFile(), 9, "Uus, Liige B66", 5, "Reis", LocalDate.of(2026, 12, 1));

        String json = checked(file);

        assertThat(JsonPath.<Boolean>read(json, "$.onlyInSheet[0].memberKnown")).isFalse();
        assertThat(JsonPath.<String>read(json, "$.balances[0].name")).isEqualTo("Uus, Liige B66");
        assertError(takeOver(file, json, "{\"kind\":\"CLAIM\",\"row\":9}"), 400, 104);
    }

    // ---- taking over ----

    @Test
    void everythingTaken_makesTheAppLikeTheSheet() throws Exception {
        addReceipt(imported(KAI), 300);
        SheetFile file = newerFile();

        String after = bodyOf(takeOver(file, checked(file), everyRow(checked(file))).andExpect(status().isOk()));

        assertThat(counts(after)).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 0");
        assertThat(balance(imported(ANU))).isEqualTo(-3500);
        assertThat(balance(imported(KAI))).isZero();
        assertThat(balance(imported(UNKNOWN))).isZero();
        assertThat(claimsOf(ANU)).extracting(claim -> claim.getAmountCents() + " " + claim.getDescription() + " " + claim.getCity().getName())
                .containsExactly("1500 Liikmemaks Tartu", "2100 Kommers Tartu", "0 (30 klubi) Tartu", "1200 Reis Tartu", "1200 Reis Tartu");
        assertBalancesMatch();
        assertThat(entityManager.createQuery("select a.details from AuditLog a where cast(a.action as string) = 'SHEET_ROWS_TAKEN'", String.class)
                .getResultList()).containsExactly("lisatud 2; muudetud 1; kustutatud 2; liikmeid uues järjekorras 0");
        assertThat(counts(checked(file))).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 0");
    }

    @Test
    void onlyTheChosenRow_isTaken_toTheChosenCity() throws Exception {
        SheetFile file = newerFile();

        String after = bodyOf(takeOver(file, checked(file), "{\"kind\":\"CLAIM\",\"row\":9,\"cityId\":" + tallinn.getId() + "}").andExpect(status().isOk()));

        assertThat(counts(after)).startsWith("sheet 1, app 1, changed 1");
        assertThat(claimsOf(ANU).getLast().getCity().getId()).isEqualTo(tallinn.getId());
        assertBalancesMatch();
    }

    // What the comparison does not look at is kept where the sheet has nothing
    @Test
    void changedRow_keepsItsCommentAndDueDate() throws Exception {
        Claim claim = claimsOf(ANU).get(1);
        claimService.updateClaim(claim.getId(), claim.getVersion(), new ClaimData(claim.getMember().getId(), tartu.getId(), 2000, "Kommers",
                claim.getClaimDate(), LocalDate.of(2026, 12, 24), null, null, "Lepitud"), admin.getId());
        SheetFile file = new SheetFile().set("Nõuded", 4, "B", 21);

        takeOver(file, checked(file), everyRow(checked(file))).andExpect(status().isOk());

        Claim changed = claimsOf(ANU).get(1);
        assertThat(changed.getAmountCents()).isEqualTo(2100);
        assertThat(changed.getNote()).isEqualTo("Lepitud");
        assertThat(changed.getDueDate()).isEqualTo(LocalDate.of(2026, 12, 24));
    }

    @Test
    void foundPayer_getsTheReceipt_inTheirCity() throws Exception {
        SheetFile file = new SheetFile().set("Laekumised", 5, "A", UKU);
        String json = checked(file);
        assertThat(JsonPath.<String>read(json, "$.changed[0].cityName")).isEqualTo("Tallinn");

        String after = bodyOf(takeOver(file, json, everyRow(json)).andExpect(status().isOk()));

        assertThat(counts(after)).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 0");
        assertThat(balance(imported(UKU))).isEqualTo(-930);
        assertBalancesMatch();
    }

    // The same rows in another order are paid in another order
    @Test
    void order_isTakenFromTheSheet_withoutMovingTheBar() throws Exception {
        purchase(imported(ANU), tartu, 450, "2026-12-31T20:00:00+02:00");
        // After the purchase
        claimService.addClaim(new ClaimData(imported(ANU).getId(), tartu.getId(), 300, "Reis", LocalDate.of(2026, 12, 1), null, null, null, null),
                ClaimTypeEnum.MANUAL, null, admin.getId());
        forget();
        SheetFile file = new SheetFile();
        claim(file, 2, ANU, 3, "Reis", LocalDate.of(2026, 12, 1));
        claim(file, 9, ANU, 15, "Liikmemaks", LocalDate.of(2026, 9, 1));
        String json = checked(file);
        assertThat(counts(json)).startsWith("sheet 0, app 0, changed 0, order 1, balance 0");
        assertThat(JsonPath.<List<String>>read(json, "$.reorderedMembers")).containsExactly(ANU);
        List<Long> places = claimsOf(ANU).stream().map(Claim::getPosition).toList();
        Object bar = entityManager.createQuery("select p.position from Purchase p order by p.id desc limit 1").getSingleResult();

        String after = bodyOf(takeOver(file, json, "").andExpect(status().isOk()));

        assertThat(counts(after)).isEqualTo("sheet 0, app 0, changed 0, order 0, balance 0, month 0, bar 0");
        assertThat(claimsOf(ANU)).extracting(Claim::getDescription).containsExactly("Reis", "Kommers", "(30 klubi)", "Liikmemaks");
        assertThat(claimsOf(ANU)).extracting(Claim::getPosition).containsExactlyElementsOf(places);
        assertThat(entityManager.createQuery("select p.position from Purchase p order by p.id desc limit 1").getSingleResult()).isEqualTo(bar);
        assertBalancesMatch();
    }

    // ---- refused ----

    @Test
    void rowChangedAfterTheComparison_isRefused_andNothingIsTaken() throws Exception {
        SheetFile file = newerFile();
        String json = checked(file);
        Claim claim = claimsOf(ANU).get(1);
        long comparedVersion = claim.getVersion();
        claimService.updateClaim(claim.getId(), comparedVersion, new ClaimData(claim.getMember().getId(), tartu.getId(), 1999, "Kommers",
                claim.getClaimDate(), null, null, null, null), admin.getId());

        assertError(takeOver(file, json, "{\"kind\":\"CLAIM\",\"row\":4,\"id\":" + claim.getId() + ",\"version\":" + comparedVersion + "}"), 409, 181);
        // Not a difference at all
        assertError(takeOver(file, json, "{\"kind\":\"CLAIM\",\"row\":2}"), 409, 181);
    }

    @Test
    void wrongRequests_areRefused() throws Exception {
        SheetFile file = newerFile();
        String json = checked(file);

        assertError(takeOver(file, json, "{\"kind\":\"CLAIM\",\"row\":9},{\"kind\":\"CLAIM\",\"row\":9}"), 400, 104);
        assertError(takeOver(file, json, "{\"row\":9}"), 400, 103);
        assertError(takeOver(new SheetFile(), json, ""), 409, 177);
        assertError(check("tekst".getBytes(StandardCharsets.UTF_8)), 400, 175);
    }

    // The app's row would look like one that the sheet does not have
    @Test
    void unreadableRow_stopsTheTakeOver() throws Exception {
        SheetFile file = new SheetFile().set("Nõuded", 4, "B", "kakskümmend");

        String json = checked(file);

        assertThat(JsonPath.<Boolean>read(json, "$.canTakeOver")).isFalse();
        assertThat(JsonPath.<Integer>read(json, "$.problems[0].row")).isEqualTo(4);
        assertError(takeOver(file, json, everyRow(json)), 400, 176);
    }

    @Test
    void endedParallelUse_cannotBeComparedOrEndedAgain() throws Exception {
        SheetFile file = newerFile();
        String json = checked(file);

        send(post(IMPORT + "/end-parallel-use").session(adminSession)).andExpect(status().isOk())
                .andExpect(jsonPath("$.parallelEndedBy").value(admin.getDisplayName()));

        send(get(IMPORT).session(adminSession)).andExpect(jsonPath("$.parallelEndedAt").isNotEmpty());
        assertError(check(file.toBytes()), 403, 180);
        assertError(takeOver(file, json, ""), 403, 180);
        assertError(send(post(IMPORT + "/end-parallel-use").session(adminSession)), 403, 180);
        send(get(CHECKS).session(adminSession)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void onlyAdminMayCompare() throws Exception {
        SheetFile file = newerFile();
        String json = checked(file);
        adminSession = testSessions.memberSession();
        assertError(check(file.toBytes()), 403, 118);
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        giveEveryPage(treasurer);
        adminSession = testSessions.passwordSession(treasurer);

        assertError(check(file.toBytes()), 403, 167);
        assertError(takeOver(file, json, ""), 403, 167);
        assertError(send(post(IMPORT + "/end-parallel-use").session(adminSession)), 403, 167);
    }

    // ---- helpers ----

    // Two equal new claims, one changed amount, one claim gone
    private static SheetFile newerFile() {
        SheetFile file = new SheetFile().set("Nõuded", 4, "B", 21);
        for (char column = 'A'; column <= 'L'; column++) {
            file.set("Nõuded", 6, String.valueOf(column), null);
        }
        claim(file, 9, ANU, 12, "Reis", LocalDate.of(2026, 11, 1));
        return claim(file, 10, ANU, 12, "Reis", LocalDate.of(2026, 11, 1));
    }

    private static SheetFile claim(SheetFile file, int row, String name, Number amount, String description, LocalDate date) {
        return file.set("Nõuded", row, "A", name).set("Nõuded", row, "B", amount).set("Nõuded", row, "C", description).set("Nõuded", row, "D", date);
    }

    private static String counts(String json) {
        Map<String, Object> summary = JsonPath.read(json, "$.summary");
        return "sheet " + summary.get("onlyInSheetCount") + ", app " + summary.get("onlyInAppCount") + ", changed " + summary.get("changedCount")
                + ", order " + summary.get("orderCount") + ", balance " + summary.get("balanceCount") + ", month " + summary.get("monthCount")
                + ", bar " + summary.get("barCount");
    }

    private static List<String> rows(String json, String list) {
        return JsonPath.<List<Map<String, Object>>>read(json, "$." + list).stream().map(row -> {
            Map<?, ?> values = (Map<?, ?>) row.get("sheet");
            return row.get("kind") + " " + row.get("row") + " " + row.get("id") + " " + values.get("name") + " " + values.get("amountCents") + " "
                    + values.get("description") + " " + row.get("cityName");
        }).toList();
    }

    // Everything in the three lists
    private static String everyRow(String json) {
        return Stream.of("onlyInSheet", "onlyInApp", "changed").flatMap(list -> JsonPath.<List<Map<String, Object>>>read(json, "$." + list).stream())
                .map(row -> "{\"kind\":\"" + row.get("kind") + "\",\"row\":" + row.get("row") + ",\"id\":" + row.get("id") + ",\"version\":"
                        + row.get("version") + "}").collect(Collectors.joining(","));
    }

    private String checked(SheetFile file) throws Exception {
        return bodyOf(check(file.toBytes()).andExpect(status().isCreated()));
    }

    private ResultActions check(byte[] file) throws Exception {
        return send(multipart(CHECKS).file(part(file)).session(adminSession));
    }

    private ResultActions takeOver(SheetFile file, String json, String rows) throws Exception {
        return sendFile(TAKE_OVER, file.toBytes(), "{\"fileHash\":\"" + JsonPath.read(json, "$.fileHash") + "\",\"rows\":[" + rows + "]}");
    }

    private ResultActions sendFile(String path, byte[] file, String request) throws Exception {
        return send(multipart(path).file(part(file))
                .file(new MockMultipartFile("request", null, MediaType.APPLICATION_JSON_VALUE, request.getBytes(StandardCharsets.UTF_8)))
                .session(adminSession));
    }

    private void addReceipt(Member member, long amountCents) {
        receiptService.addReceipt(new ReceiptData(member.getId(), tartu.getId(), amountCents, "Proov", LocalDate.of(2026, 12, 2), null, null, null),
                admin.getId());
        forget();
    }

    private void purchase(Member member, City city, long totalCents, String time) {
        Purchase purchase = new Purchase();
        purchase.setMember(entityManager.find(Member.class, member.getId()));
        purchase.setCity(entityManager.find(City.class, city.getId()));
        purchase.setTotalCents(totalCents);
        purchase.setStatus(PurchaseStatusEnum.COMPLETED);
        purchase.setPaymentMethod(PaymentMethodEnum.BALANCE);
        purchase.setCreatedAt(OffsetDateTime.parse(time));
        entityManager.persist(purchase);
        accountService.post(AccountPosting.purchase(purchase.getMember(), totalCents, purchase));
        forget();
    }

    private List<Claim> claimsOf(String registerName) {
        return entityManager.createQuery("select c from Claim c join fetch c.city where c.member.registerName = :name and c.deletedAt is null "
                + "order by c.position", Claim.class).setParameter("name", registerName).getResultList();
    }

    // All cities together, as the app keeps it: negative = a debt
    private long balance(Member member) {
        return entityManager.createQuery("select sum(b.balanceCents) from MemberBalance b where b.id.memberId = :memberId", Long.class)
                .setParameter("memberId", member.getId()).getSingleResult();
    }

    private City cityNamed(String name) {
        List<City> found = entityManager.createQuery("select c from City c where c.name = :name", City.class).setParameter("name", name).getResultList();
        City city = found.isEmpty() ? testData.city(name, true) : found.getFirst();
        city.setActive(true);
        return city;
    }

    private void giveEveryPage(Member holder) {
        Role role = new Role();
        role.setName("Laekur B65");
        for (AdminPageEnum page : AdminPageEnum.values()) {
            role.getPermissions().put(page, PermissionLevelEnum.EDIT);
        }
        role.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(role);
        entityManager.persist(new MemberRole(holder.getId(), role.getId()));
        forget();
    }

    private Member imported(String registerName) {
        return memberRepository.findByRegisterName(registerName).orElseThrow();
    }

    private void assertBalancesMatch() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    private static MockMultipartFile part(byte[] file) {
        return new MockMultipartFile("file", "tabel.xlsx", MediaType.APPLICATION_OCTET_STREAM_VALUE, file);
    }

    private ResultActions send(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        forget();
        ResultActions result = mockMvc.perform(request.with(csrf()));
        forget();
        return result;
    }

    private static void assertError(ResultActions result, int httpStatus, int errorCode) throws Exception {
        result.andExpect(status().is(httpStatus)).andExpect(jsonPath("$.errorCode").value(errorCode));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
