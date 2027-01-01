package ee.revkassa.service;

import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.member.MainUnitEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.sheetimport.LedgerRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Writes the sheet's members, claims and receipts. There are tens of thousands of rows, so they are inserted in bulk and
 * not through ClaimService; the ledger and the balances follow the rule of AccountService: every claim and receipt with
 * an amount and a member has one ledger row, and a balance is their sum.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class SheetImportWriter {

    static final String NO_DESCRIPTION = "selgituseta";

    private static final int BATCH_SIZE = 1000;
    // In the order purchases and payments change them
    private static final String LOCK = "lock table member, purchase, claim, receipt, member_balance, sheet_import in exclusive mode";

    private final MemberRepository memberRepository;
    private final CityRepository cityRepository;
    private final JdbcTemplate jdbcTemplate;
    private final RevkassaProperties properties;
    private final Clock clock;

    // Until the import ends the app can read but not change these, so no purchase or claim lands between the moved rows
    public void lockTables() {
        jdbcTemplate.execute(LOCK);
    }

    /**
     * Puts each member's rows in the given order. They only change places with each other, so the member's other rows and
     * bar purchases stay where they were.
     *
     * @param members the rows of one member in each
     */
    public void reorder(SheetRowKindEnum kind, Collection<List<LedgerRow>> members) {
        String table = kind == SheetRowKindEnum.CLAIM ? "claim" : "receipt";
        List<Object[]> moved = new ArrayList<>();
        for (List<LedgerRow> rows : members) {
            List<Long> places = rows.stream().map(LedgerRow::position).sorted().toList();
            for (int i = 0; i < rows.size(); i++) {
                if (!places.get(i).equals(rows.get(i).position())) {
                    moved.add(new Object[]{-places.get(i), rows.get(i).id()});
                }
            }
        }
        // Through negative numbers, as in moveRowsBehindSheet
        jdbcTemplate.batchUpdate("update " + table + " set position = ? where id = ?", moved);
        jdbcTemplate.update("update " + table + " set position = -position where position < 0");
    }

    public void write(SheetData sheet, SheetImportPlan plan, Long adminId) {
        Map<String, SheetMember> membersByName = new HashMap<>();
        plan.members().forEach(member -> membersByName.put(SheetData.keyOf(member.name()), member));
        Map<String, Long> memberIds = saveMembers(plan.members());
        long lastRow = moveRowsBehindSheet(sheet);
        insertClaims(sheet.claims(), membersByName, memberIds, adminId);
        insertReceipts(sheet.receipts(), plan, membersByName, memberIds, adminId);
        insertLedgerRows(lastRow);
        addToBalances(lastRow);
    }

    // ---- members ----

    // Accounts first, so a name or email they give up is free for a new member
    private Map<String, Long> saveMembers(List<SheetMember> members) {
        List<City> cities = cityRepository.findAllActive();
        Map<String, Long> memberIds = new HashMap<>();
        members.stream().filter(member -> member.account() != null).forEach(member -> {
            Member account = member.account();
            account.setEmail(member.email());
            fill(account, member, cities);
            memberIds.put(SheetData.keyOf(member.name()), account.getId());
        });
        memberRepository.flush();
        members.stream().filter(member -> member.account() == null)
                .forEach(member -> memberIds.put(SheetData.keyOf(member.name()), memberRepository.save(createMember(member, cities)).getId()));
        memberRepository.flush();
        return memberIds;
    }

    // Nobody gets an email or a PIN. Former members and names outside the register cannot log in until an admin lets them
    private Member createMember(SheetMember sheetMember, List<City> cities) {
        SheetPerson person = sheetMember.person();
        Member member = new Member();
        member.setDisplayName(sheetMember.displayName());
        member.setEmail(sheetMember.email());
        member.setRole(MemberRoleEnum.MEMBER);
        member.setActive(person != null && person.alive() && !person.resigned());
        member.setHomeCity(sheetMember.city());
        member.setLevel(sheetMember.level());
        member.setCreatedAt(OffsetDateTime.now(clock));
        fill(member, sheetMember, cities);
        return member;
    }

    // An account keeps its own name, home city, role, PIN and password
    private static void fill(Member member, SheetMember sheetMember, List<City> cities) {
        member.setRegisterName(sheetMember.name());
        SheetPerson person = sheetMember.person();
        if (person == null) {
            return;
        }
        member.setLevel(sheetMember.level());
        member.setMainUnit(toMainUnit(person));
        member.setConventCity(SheetImportPlanner.findCity(person.convent(), cities).orElse(null));
        member.setResidenceCity(SheetImportPlanner.findCity(person.residence(), cities).orElse(null));
        member.setResigned(person.resigned());
        member.setResignedOn(person.resignedOn());
        member.setDeceased(!person.alive());
        member.setFlatFeeClub(person.clubMember());
        member.setDisciplined(person.disciplined());
        member.setTreasurerAgreement(person.agreement());
        member.setDuesExemptUntil(person.duesExemptUntil());
        member.setRepartExemptUntil(person.repartExemptUntil());
    }

    private static MainUnitEnum toMainUnit(SheetPerson person) {
        if (person.isOfActiveUnit()) {
            return MainUnitEnum.ACTIVE;
        }
        return person.isOfAlumniUnit() ? MainUnitEnum.ALUMNI : null;
    }

    // ---- claims and receipts ----

    /**
     * The sheet's rows keep their row numbers as positions; everything already in the app moves behind them, in the same
     * order.
     *
     * @return the last row number: a claim or receipt up to it is from the sheet
     */
    private long moveRowsBehindSheet(SheetData sheet) {
        long lastRow = Stream.concat(sheet.claims().stream().map(SheetClaim::row), sheet.receipts().stream().map(SheetReceipt::row))
                .mapToLong(Integer::longValue).max().orElse(0);
        for (String table : List.of("claim", "receipt", "purchase")) {
            // Through negative numbers: a position is unique also while the rows are being moved
            jdbcTemplate.update("update " + table + " set position = -(position + ?)", lastRow);
            jdbcTemplate.update("update " + table + " set position = -position");
        }
        jdbcTemplate.queryForObject("select setval('ledger_position_seq', (select last_value from ledger_position_seq) + ?)", Long.class, lastRow);
        return lastRow;
    }

    private void insertClaims(List<SheetClaim> claims, Map<String, SheetMember> members, Map<String, Long> memberIds, Long adminId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbcTemplate.batchUpdate("""
                insert into claim (member_id, city_id, position, amount_cents, description, claim_date, due_date, source, transaction_type, note,
                                   type, created_by, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'IMPORT', ?, ?)""", claims, BATCH_SIZE, (statement, claim) -> {
            String key = SheetData.keyOf(claim.name());
            statement.setLong(1, memberIds.get(key));
            statement.setLong(2, members.get(key).city().getId());
            statement.setLong(3, claim.row());
            statement.setLong(4, claim.amountCents());
            statement.setString(5, claim.description() == null ? NO_DESCRIPTION : claim.description());
            statement.setObject(6, claim.date());
            statement.setObject(7, claim.date().plusDays(properties.claim().dueDays()));
            statement.setString(8, claim.source());
            statement.setString(9, claim.transactionType());
            statement.setString(10, claim.note());
            statement.setLong(11, adminId);
            statement.setObject(12, now);
        });
    }

    private void insertReceipts(List<SheetReceipt> receipts, SheetImportPlan plan, Map<String, SheetMember> members, Map<String, Long> memberIds,
                                Long adminId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbcTemplate.batchUpdate("""
                insert into receipt (member_id, city_id, position, amount_cents, description, receipt_date, source, transaction_type, note,
                                     created_by, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", receipts, BATCH_SIZE, (statement, receipt) -> {
            String key = SheetData.keyOf(receipt.name());
            City city = receipt.name() == null ? plan.payerlessCities().get(receipt.row()) : members.get(key).city();
            statement.setObject(1, receipt.name() == null ? null : memberIds.get(key), Types.BIGINT);
            statement.setLong(2, city.getId());
            statement.setLong(3, receipt.row());
            statement.setLong(4, receipt.amountCents());
            statement.setString(5, receipt.description());
            statement.setObject(6, receipt.date());
            statement.setString(7, receipt.source());
            statement.setString(8, receipt.transactionType());
            statement.setString(9, receipt.note());
            statement.setLong(10, adminId);
            statement.setObject(11, now);
        });
    }

    // ---- ledger ----

    // Dated by the claim or receipt (noon club time), so the member's history and the next invoice show them in their own month
    private void insertLedgerRows(long lastRow) {
        String zone = ClockConfig.APP_ZONE.getId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbcTemplate.update("""
                insert into account_entry (member_id, city_id, type, amount_cents, claim_id, receipt_id, created_by, created_at)
                select member_id, city_id, type, amount_cents, claim_id, receipt_id, created_by, least((day + time '12:00') at time zone ?, ?)
                from (
                    select member_id, city_id, 'CLAIM' as type, -amount_cents as amount_cents, id as claim_id, cast(null as bigint) as receipt_id,
                           created_by, claim_date as day, position
                    from claim where position <= ? and amount_cents <> 0
                    union all
                    select member_id, city_id, 'RECEIPT', amount_cents, null, id, created_by, receipt_date, position
                    from receipt where position <= ? and amount_cents <> 0 and member_id is not null
                ) item
                order by day, type, position""", zone, now, lastRow, lastRow);
    }

    private void addToBalances(long lastRow) {
        jdbcTemplate.update("""
                insert into member_balance (member_id, city_id, balance_cents)
                select e.member_id, e.city_id, sum(e.amount_cents)
                from account_entry e left join claim c on c.id = e.claim_id left join receipt r on r.id = e.receipt_id
                where c.position <= ? or r.position <= ?
                group by e.member_id, e.city_id
                on conflict (member_id, city_id) do update set balance_cents = member_balance.balance_cents + excluded.balance_cents""",
                lastRow, lastRow);
    }
}
