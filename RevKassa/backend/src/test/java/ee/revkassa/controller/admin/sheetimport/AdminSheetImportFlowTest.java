package ee.revkassa.controller.admin.sheetimport;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimState;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.MainUnitEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.memberrole.MemberRole;
import ee.revkassa.persistence.receipt.Receipt;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.persistence.role.Role;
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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static ee.revkassa.testdata.SheetFile.ANU;
import static ee.revkassa.testdata.SheetFile.ANU_EMAIL;
import static ee.revkassa.testdata.SheetFile.KAI;
import static ee.revkassa.testdata.SheetFile.MATI;
import static ee.revkassa.testdata.SheetFile.UKU;
import static ee.revkassa.testdata.SheetFile.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B65: the treasurer's sheet from upload to balances, with the made-up SheetFile. Real security chain and PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class, FakeMailer.Config.class})
class AdminSheetImportFlowTest {

    private static final String PREVIEW = "/api/admin/import/preview";
    private static final String IMPORT = "/api/admin/import";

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
    private ClaimRepository claimRepository;
    @Autowired
    private ReceiptRepository receiptRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private MockHttpSession adminSession;
    private City tartu;
    private City tallinn;

    @BeforeEach
    void prepare() throws Exception {
        entityManager.createQuery("delete from SheetImport").executeUpdate();
        tartu = cityNamed("Tartu");
        tallinn = cityNamed("Tallinn");
        admin = testSessions.createMember(MemberRoleEnum.ADMIN);
        adminSession = testSessions.passwordSession(admin);
        forget();
    }

    // ---- preview ----

    @Test
    void preview_showsWhoGetsTheRows_andSavesNothing() throws Exception {
        long membersBefore = memberRepository.count();

        String json = bodyOf(preview(new SheetFile().toBytes()).andExpect(status().isOk()));

        assertThat(JsonPath.<Boolean>read(json, "$.importable")).isTrue();
        assertThat(JsonPath.<Integer>read(json, "$.claimCount")).isEqualTo(7);
        assertThat(JsonPath.<Integer>read(json, "$.receiptCount")).isEqualTo(4);
        assertThat(JsonPath.<List<Map<String, Object>>>read(json, "$.members").stream().map(member -> member.get("registerName") + " "
                + member.get("cityName") + " " + member.get("cityReason") + " " + member.get("levelName") + " " + member.get("owedCents")
                + " " + member.get("claimCount") + "/" + member.get("receiptCount"))).containsExactly(
                ANU + " Tartu CONVENT ksv! 1000 3/1",
                MATI + " Tallinn PAYMENTS lihtl! -250 1/1",
                UKU + " Tallinn RESIDENCE vil! 1230 2/1",
                KAI + " Tartu DEFAULT vil! 0 0/0",
                UNKNOWN + " Tartu DEFAULT " + firstLevelName() + " 700 1/0");
        assertThat(problems(json)).containsExactlyInAnyOrder("NOT_IN_REGISTER null " + UNKNOWN, "EMAIL_MISSING 3 " + UKU,
                "EMAIL_UNREADABLE 4 " + MATI, "DESCRIPTION_MISSING 5 " + MATI, "PAYER_MISSING 5 null");
        assertThat(memberRepository.count()).isEqualTo(membersBefore);
        assertThat(importedClaims()).isEmpty();
    }

    @Test
    void preview_marksTheSheetsKnownMistakesAsExpected() throws Exception {
        String json = bodyOf(preview(new SheetFile().toBytes()));

        assertThat(JsonPath.<Integer>read(json, "$.unexpectedDifferenceCount")).isZero();
        assertThat(JsonPath.<List<String>>read(json, "$.differences[*].kind"))
                .containsExactlyInAnyOrder("RECEIPT_UNUSED", "RECEIPT_STATUS", "BALANCE");
    }

    @Test
    void preview_findsPlantedDifferences() throws Exception {
        byte[] file = new SheetFile().set("Nõuded", 4, "K", 12).set("Laekumised", 4, "K", "Ettemaks").set("Täidetud nõuded", 5, "F", LocalDate.of(2026, 9, 11))
                .set("Tegevkonvendi võlad", 9, "G", 11).set("Igakuised tulud", 12, "I", 36).set("Igakuised tulud", 11, "C", 2).toBytes();

        String json = bodyOf(preview(file));

        List<String> unexpected = JsonPath.<List<Map<String, Object>>>read(json, "$.differences[?(@.expected == false)]").stream()
                .map(difference -> difference.get("kind") + " " + difference.get("row") + " " + difference.get("registerName")).toList();
        assertThat(unexpected).containsExactlyInAnyOrder("CLAIM_REMAINING 4 " + ANU, "RECEIPT_STATUS 4 " + MATI, "SETTLED_CLAIM null " + ANU,
                "SETTLED_CLAIM null " + ANU, "BALANCE null " + ANU, "RECENT_MONTH null null", "MONTH_CLAIM_NAME null null");
        assertThat(JsonPath.<List<String>>read(json, "$.differences[?(@.kind == 'CLAIM_REMAINING')].sheetValue").getFirst()).startsWith("12,00");
        assertThat(JsonPath.<List<String>>read(json, "$.differences[?(@.kind == 'CLAIM_REMAINING')].appValue").getFirst()).startsWith("10,00");
    }

    @Test
    void preview_sharedEmail_isLeftOutForBoth() throws Exception {
        String json = bodyOf(preview(new SheetFile().set("Andmed", 3, "C", ANU_EMAIL.toUpperCase()).toBytes()));

        assertThat(problems(json)).contains("EMAIL_SHARED 2 " + ANU, "EMAIL_SHARED 3 " + UKU);
        assertThat(JsonPath.<List<String>>read(json, "$.members[?(@.registerName == '" + ANU + "')].email")).containsExactly((String) null);
    }

    // ---- import ----

    @Test
    void import_savesMembersByTheSheet() throws Exception {
        importSheet(new SheetFile().toBytes()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.imported").value(true)).andExpect(jsonPath("$.memberCount").value(5))
                .andExpect(jsonPath("$.claimCount").value(7)).andExpect(jsonPath("$.receiptCount").value(4))
                .andExpect(jsonPath("$.differenceCount").value(3)).andExpect(jsonPath("$.importedBy").value(admin.getDisplayName()));

        Member anu = imported(ANU);
        assertThat(anu.getDisplayName()).isEqualTo("Anu Kask");
        assertThat(anu.getEmail()).isEqualTo(ANU_EMAIL);
        assertThat(anu.getMainUnit()).isEqualTo(MainUnitEnum.ACTIVE);
        assertThat(anu.getConventCity().getId()).isEqualTo(tartu.getId());
        assertThat(anu.getResidenceCity().getId()).isEqualTo(tallinn.getId());
        assertThat(anu.getTreasurerAgreement()).isEqualTo("Maksab osade kaupa");
        assertThat(anu.getActive()).isTrue();

        Member uku = imported(UKU);
        assertThat(uku.getFlatFeeClub()).isTrue();
        assertThat(uku.getDuesExemptUntil()).isEqualTo(Member.UNLIMITED);
        assertThat(uku.getRepartExemptUntil()).isEqualTo(LocalDate.of(2027, 6, 30));

        Member mati = imported(MATI);
        assertThat(mati.getLevel().getName()).isEqualTo("lihtl!");
        assertThat(mati.getResigned()).isTrue();
        assertThat(mati.getResignedOn()).isNull();
        assertThat(mati.getActive()).isFalse();
        assertThat(mati.getEmail()).isNull();

        Member kai = imported(KAI);
        assertThat(kai.getLevel().getName()).isEqualTo("vil!");
        assertThat(kai.getDisciplined()).isTrue();
        assertThat(kai.getResigned()).isFalse();

        assertThat(imported(UNKNOWN).getActive()).isFalse();
        assertThat(imported(UNKNOWN).getDisplayName()).isEqualTo("Isik B65 Tundmatu");
        assertThat(memberRepository.findByRegisterName(SheetFile.JAAN)).isEmpty();
        assertThat(List.of(anu, uku, mati, kai)).allSatisfy(member -> {
            assertThat(member.getPinHmac()).isNull();
            assertThat(member.getPasswordHash()).isNull();
        });
    }

    @Test
    void import_savesRowsInTheSheetsOrder_withBalances() throws Exception {
        importSheet(new SheetFile().toBytes()).andExpect(status().isCreated());

        List<Claim> claims = importedClaims();
        assertThat(claims).extracting(claim -> claim.getPosition() + " " + claim.getAmountCents() + " " + claim.getDescription() + " " + claim.getNote())
                .containsExactly("2 1500 Liikmemaks Märkus", "3 1000 Kommers Lahtri märkus", "4 2000 Kommers null", "5 550 selgituseta null",
                        "6 700 Õlu null", "7 0 (30 klubi) null", "8 1230 Repart null");
        assertThat(claims.getFirst().getTransactionType()).isEqualTo("09-2026");
        assertThat(claims.getFirst().getSource()).isEqualTo("Lisatud 01.09");
        assertThat(claims.getFirst().getDueDate()).isEqualTo(LocalDate.of(2026, 9, 22));
        List<Receipt> receipts = entityManager.createQuery("select r from Receipt r where r.position <= 8 order by r.position", Receipt.class).getResultList();
        assertThat(receipts).extracting(receipt -> receipt.getPosition() + " " + receipt.getAmountCents() + " " + receipt.getSource() + " "
                + receipt.getTransactionType() + " " + receipt.getNote()).containsExactly("2 2500 Swed Tartu MK Vaata üle", "3 1000 Sularaha null null",
                "4 800 Swed Tallinn null null", "5 300 Swed Tartu null null");
        assertThat(receipts.getLast().getMember()).isNull();
        assertThat(receipts.getLast().getCity().getId()).isEqualTo(tartu.getId());
        assertThat(balance(imported(ANU), tartu)).isEqualTo(-1000);
        assertThat(balance(imported(UKU), tallinn)).isEqualTo(-1230);
        assertThat(balance(imported(MATI), tallinn)).isEqualTo(250);
        assertBalancesMatch();
    }

    // The preview calculates in Java and the app in SQL: they must agree
    @Test
    void import_givesTheStatesThePreviewCalculated() throws Exception {
        importSheet(new SheetFile().toBytes()).andExpect(status().isCreated());

        assertThat(claimRepository.findStates(null, null, false)).filteredOn(state -> state.getPosition() <= 8).extracting(AdminSheetImportFlowTest::text)
                .containsExactly("2 0 SETTLED 2026-09-10", "3 0 SETTLED 2026-09-12", "4 1000 PARTLY_SETTLED null", "5 0 SETTLED 2026-10-10",
                        "6 700 OPEN null", "7 0 SETTLED 2026-10-03", "8 1230 OPEN null");
        assertThat(receiptRepository.findStates(null, null, false)).filteredOn(state -> state.getPosition() <= 8)
                .extracting(state -> state.getPosition() + " " + state.getUnusedCents() + " " + state.getStatus())
                .containsExactly("2 0 USED", "3 0 USED", "4 250 PARTLY_USED", "5 300 PREPAYMENT");
    }

    @Test
    void import_datesTheLedgerByTheRow_andIsLoggedOnce() throws Exception {
        long logged = countOf("select count(a) from AuditLog a");

        importSheet(new SheetFile().toBytes()).andExpect(status().isCreated());

        assertThat(entityManager.createQuery("select cast(e.createdAt as LocalDate) from AccountEntry e where e.member.registerName = :name "
                + "order by e.createdAt", LocalDate.class).setParameter("name", ANU).getResultList())
                .containsExactly(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 10));
        assertThat(countOf("select count(a) from AuditLog a")).isEqualTo(logged + 1);
        assertThat(entityManager.createQuery("select a.details from AuditLog a where cast(a.action as string) = 'SHEET_IMPORTED'", String.class).getResultList())
                .containsExactly("liikmeid 5; nõudeid 7; laekumisi 4; erinevusi tabelist 3");
    }

    @Test
    void existingAccount_isFoundByEmail_andItsRowsGoBehindTheSheets() throws Exception {
        Member account = testData.member(ANU_EMAIL, "b65-pin-hmac");
        Long first = claimService.addClaim(claimData(account, 1500, LocalDate.of(2026, 9, 1)), ClaimTypeEnum.MANUAL, null, admin.getId());
        Long second = claimService.addClaim(claimData(account, 100, LocalDate.of(2026, 9, 1)), ClaimTypeEnum.MANUAL, null, admin.getId());
        Long receipt = receiptService.addReceipt(new ReceiptData(account.getId(), tartu.getId(), 2500, null, LocalDate.of(2026, 9, 10), null, null, null),
                admin.getId());
        forget();

        String json = bodyOf(preview(new SheetFile().toBytes()));
        assertThat(JsonPath.<List<Integer>>read(json, "$.members[?(@.registerName == '" + ANU + "')].memberId")).containsExactly(account.getId().intValue());
        assertThat(JsonPath.<List<Integer>>read(json, "$.duplicates[*].row")).containsExactly(2, 2);
        assertThat(JsonPath.<List<Integer>>read(json, "$.duplicates[*].claimId")).containsExactly(first.intValue(), null);
        assertThat(JsonPath.<List<Integer>>read(json, "$.duplicates[*].receiptId")).containsExactly(null, receipt.intValue());

        importSheet(new SheetFile().toBytes()).andExpect(status().isCreated());

        Member anu = imported(ANU);
        assertThat(anu.getId()).isEqualTo(account.getId());
        assertThat(anu.getDisplayName()).isEqualTo(account.getDisplayName());
        assertThat(anu.getPinHmac()).isEqualTo("b65-pin-hmac");
        assertThat(anu.getLevel().getName()).isEqualTo("ksv!");
        long firstPosition = entityManager.find(Claim.class, first).getPosition();
        assertThat(firstPosition).isGreaterThan(8);
        assertThat(entityManager.find(Claim.class, second).getPosition()).isGreaterThan(firstPosition);
        assertBalancesMatch();
        // A claim added now is the last one
        Long third = claimService.addClaim(claimData(anu, 100, LocalDate.of(2026, 1, 1)), ClaimTypeEnum.MANUAL, null, admin.getId());
        forget();
        assertThat(countOf("select count(c) from Claim c where c.position >= " + entityManager.find(Claim.class, third).getPosition())).isEqualTo(1);
    }

    @Test
    void adminsChoices_replaceTheGuesses() throws Exception {
        Member sameEmail = testData.member(ANU_EMAIL, "b65-pin-1");
        Member uku = testData.member("uku-b65@example.org", "b65-pin-2");
        byte[] file = new SheetFile().toBytes();

        importSheet(file, hashOf(file), choice(ANU, tallinn, null) + "," + choice(UKU, tartu, uku.getId())).andExpect(status().isCreated());

        // Somebody else has the email, so the new member gets none
        assertThat(imported(ANU).getId()).isNotEqualTo(sameEmail.getId());
        assertThat(imported(ANU).getEmail()).isNull();
        assertThat(balance(imported(ANU), tallinn)).isEqualTo(-1000);
        assertThat(imported(UKU).getId()).isEqualTo(uku.getId());
        assertThat(imported(UKU).getEmail()).isEqualTo("uku-b65@example.org");
        assertThat(balance(uku, tartu)).isEqualTo(-1230);
        assertBalancesMatch();
    }

    @Test
    void wrongChoices_areRefused() throws Exception {
        Member account = testData.member("keegi-b65@example.org", "b65-pin-3");
        byte[] file = new SheetFile().toBytes();

        assertError(importSheet(file, hashOf(file), choice("Kuskil, Pole", tartu, null)), 400, 104);
        assertError(importSheet(file, hashOf(file), choice(ANU, tartu, account.getId()) + "," + choice(UKU, tartu, account.getId())), 400, 104);
        assertError(importSheet(file, hashOf(file), choice(ANU, tartu, Long.MAX_VALUE)), 400, 104);
        assertError(importSheet(file, hashOf(file), choice(ANU, testData.city("Suletud B65", false), null)), 403, 164);
        assertError(importSheet(file, hashOf(file), "{\"registerName\":\"" + ANU + "\"}"), 400, 103);
    }

    // ---- refused ----

    @Test
    void secondImport_isRefused() throws Exception {
        byte[] file = new SheetFile().toBytes();
        send(get(IMPORT).session(adminSession)).andExpect(jsonPath("$.imported").value(false));
        String hash = hashOf(file);
        importSheet(file, hash, "").andExpect(status().isCreated());

        assertError(importSheet(file, hash, ""), 403, 178);
        assertError(preview(file), 403, 178);

        assertThat(importedClaims()).hasSize(7);
        send(get(IMPORT).session(adminSession)).andExpect(jsonPath("$.imported").value(true)).andExpect(jsonPath("$.claimCount").value(7));
    }

    @Test
    void anotherFileThanPreviewed_isRefused() throws Exception {
        String previewed = hashOf(new SheetFile().toBytes());

        assertError(importSheet(new SheetFile().set("Nõuded", 2, "B", 16).toBytes(), previewed, ""), 409, 177);
        assertThat(importedClaims()).isEmpty();
    }

    @Test
    void unreadableRow_isShown_andBlocksTheImport() throws Exception {
        byte[] file = new SheetFile().set("Nõuded", 4, "B", "kakskümmend").set("Laekumised", 3, "D", null).set("Nõuded", 6, "A", null)
                .set("Nõuded", 7, "B", 1.005).set("Andmed", 6, "A", KAI.toLowerCase()).toBytes();

        String json = bodyOf(preview(file).andExpect(status().isOk()));

        assertThat(JsonPath.<Boolean>read(json, "$.importable")).isFalse();
        assertThat(JsonPath.<List<Map<String, Object>>>read(json, "$.problems[?(@.blocking == true)]"))
                .extracting(problem -> problem.get("kind") + " " + problem.get("page") + " " + problem.get("row"))
                .containsExactlyInAnyOrder("ROW_UNREADABLE Nõuded 4", "ROW_UNREADABLE Nõuded 6", "ROW_UNREADABLE Nõuded 7", "ROW_UNREADABLE Laekumised 3",
                        "NAME_REPEATED Andmed 5", "NAME_REPEATED Andmed 6");
        assertError(importSheet(file, hashOf(file), ""), 400, 176);
        assertThat(importedClaims()).isEmpty();
    }

    @Test
    void controlCharacters_areLeftOut() throws Exception {
        importSheet(new SheetFile().set("Laekumised", 2, "C", "mak_x0000_se").toBytes()).andExpect(status().isCreated());

        assertThat(entityManager.createQuery("select r.description from Receipt r where r.position = 2", String.class).getSingleResult()).isEqualTo("makse");
    }

    @Test
    void notTheTreasurersSheet_isRefused() throws Exception {
        assertError(preview("lihtsalt tekst".getBytes(StandardCharsets.UTF_8)), 400, 175);
        assertError(preview(new byte[0]), 400, 175);
        assertError(preview(new SheetFile().removePage("Laekumised").toBytes()), 400, 175);
        assertError(preview(new SheetFile().set("Nõuded", 1, "K", "Midagi muud").toBytes()), 400, 175);
        assertError(send(multipart(PREVIEW).session(adminSession)), 400, 104);
    }

    // 160 MB of zeros are a small file until they are unpacked
    @Test
    void fileThatUnpacksToTooMuch_isRefused() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("xl/workbook.xml"));
            byte[] megabyte = new byte[1024 * 1024];
            for (int i = 0; i < 160; i++) {
                zip.write(megabyte);
            }
        }

        assertError(preview(out.toByteArray()), 400, 175);
    }

    @Test
    void onlyAdminMayImport() throws Exception {
        byte[] file = new SheetFile().toBytes();
        String hash = hashOf(file);
        Member treasurer = testSessions.createMember(MemberRoleEnum.MEMBER);
        giveEveryPage(treasurer);
        adminSession = testSessions.passwordSession(treasurer);

        assertError(preview(file), 403, 167);
        assertError(importSheet(file, hash, ""), 403, 167);
        adminSession = testSessions.memberSession();
        assertError(preview(file), 403, 118);
        adminSession = testSessions.pinSession(MemberRoleEnum.ADMIN);
        assertError(importSheet(file, hash, ""), 403, 118);
        assertThat(importedClaims()).isEmpty();
    }

    // ---- helpers ----

    private City cityNamed(String name) {
        List<City> found = entityManager.createQuery("select c from City c where c.name = :name", City.class).setParameter("name", name).getResultList();
        City city = found.isEmpty() ? testData.city(name, true) : found.getFirst();
        city.setActive(true);
        return city;
    }

    private String firstLevelName() {
        return entityManager.createQuery("select l.name from MembershipLevel l where l.active = true order by l.sortOrder, l.id", String.class)
                .setMaxResults(1).getSingleResult();
    }

    private ClaimData claimData(Member member, long amountCents, LocalDate day) {
        return new ClaimData(member.getId(), tartu.getId(), amountCents, "Varasem", day, null, null, null, null);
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

    private List<Claim> importedClaims() {
        return entityManager.createQuery("select c from Claim c where c.type = :type and c.position <= 8 order by c.position", Claim.class)
                .setParameter("type", ClaimTypeEnum.IMPORT).getResultList();
    }

    private long balance(Member member, City city) {
        return entityManager.createQuery("select b.balanceCents from MemberBalance b where b.id.memberId = :memberId and b.id.cityId = :cityId", Long.class)
                .setParameter("memberId", member.getId()).setParameter("cityId", city.getId()).getSingleResult();
    }

    private long countOf(String query) {
        return entityManager.createQuery(query, Long.class).getSingleResult();
    }

    private void assertBalancesMatch() {
        assertThat(TestData.findWrongBalances(entityManager)).isEmpty();
        assertThat(TestData.findWrongClaims(entityManager)).isEmpty();
    }

    private static String text(ClaimState state) {
        return state.getPosition() + " " + state.getRemainingCents() + " " + state.getStatus() + " " + state.getSettledOn();
    }

    private static List<String> problems(String json) {
        return JsonPath.<List<Map<String, Object>>>read(json, "$.problems").stream()
                .map(problem -> problem.get("kind") + " " + problem.get("row") + " " + problem.get("registerName")).toList();
    }

    private static String choice(String name, City city, Long memberId) {
        return "{\"registerName\":\"" + name + "\",\"cityId\":" + city.getId() + ",\"memberId\":" + memberId + "}";
    }

    private ResultActions preview(byte[] file) throws Exception {
        return send(multipart(PREVIEW).file(part(file)).session(adminSession));
    }

    private String hashOf(byte[] file) throws Exception {
        return JsonPath.read(bodyOf(preview(file).andExpect(status().isOk())), "$.fileHash");
    }

    private ResultActions importSheet(byte[] file) throws Exception {
        return importSheet(file, hashOf(file), "");
    }

    private ResultActions importSheet(byte[] file, String fileHash, String choices) throws Exception {
        String request = "{\"fileHash\":\"" + fileHash + "\",\"members\":[" + choices + "]}";
        return send(multipart(IMPORT).file(part(file))
                .file(new MockMultipartFile("request", null, MediaType.APPLICATION_JSON_VALUE, request.getBytes(StandardCharsets.UTF_8)))
                .session(adminSession));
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
