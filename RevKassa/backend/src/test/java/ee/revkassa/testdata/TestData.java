package ee.revkassa.testdata;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershipcharge.MembershipCharge;
import ee.revkassa.persistence.membershipcharge.MembershipChargeStatusEnum;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.trusteddevice.TrustedDevice;
import ee.revkassa.service.AccountPosting;
import ee.revkassa.service.AccountService;
import jakarta.persistence.EntityManager;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

import java.time.OffsetDateTime;
import java.time.YearMonth;

/**
 * Creates the rows a test needs itself, so tests do not depend on docs/database/3_import.sql contents.
 * Use inside a @Transactional test: everything is rolled back afterwards.
 */
@TestComponent
@RequiredArgsConstructor
public class TestData {

    private final EntityManager entityManager;

    public Member member(String email, String pinHmac) {
        Member member = new Member();
        member.setEmail(email);
        member.setDisplayName("Test " + email);
        member.setPinHmac(pinHmac);
        member.setRole(MemberRoleEnum.MEMBER);
        member.setActive(true);
        member.setLevel(firstLevel());
        member.setHomeCity(firstCity());
        member.setCreatedAt(OffsetDateTime.now());
        return persist(member);
    }

    // A monthly fee as the app charged it by itself until B61, with its claim and ledger row
    public static MembershipCharge oldFee(EntityManager entityManager, AccountService accountService, Long memberId, YearMonth month, long amountCents) {
        Member member = entityManager.find(Member.class, memberId);
        MembershipCharge charge = new MembershipCharge();
        charge.setMember(member);
        charge.setCity(member.getHomeCity());
        charge.setMonth(month.atDay(1));
        charge.setLevel(member.getLevel());
        charge.setAmountCents(amountCents);
        charge.setClubFee(member.getFlatFeeClub());
        charge.setStatus(MembershipChargeStatusEnum.CHARGED);
        charge.setCreatedAt(OffsetDateTime.now());
        entityManager.persist(charge);
        accountService.post(AccountPosting.membershipFee(charge));
        entityManager.flush();
        return charge;
    }

    // The balance in the member's home city, read fresh from the database
    public static long balanceOf(EntityManager entityManager, Member member) {
        entityManager.flush();
        return entityManager.createQuery("select coalesce(sum(b.balanceCents), 0) from MemberBalance b "
                        + "where b.id.memberId = :id and b.id.cityId = (select m.homeCity.id from Member m where m.id = :id)", Long.class)
                .setParameter("id", member.getId()).getSingleResult();
    }

    // Balances that are not receipts - claims - bar purchases (B57), and claims and receipts whose ledger rows do not add
    // up to their amount (0 when deleted); must always be empty
    public static List<?> findWrongClaims(EntityManager entityManager) {
        entityManager.flush();
        return entityManager.createNativeQuery("""
                select 'balance ' || member_id || ' in city ' || city_id from member_balance b
                full join (select member_id, city_id, sum(cents) as total from (
                    select member_id, city_id, amount_cents as cents from receipt where deleted_at is null and member_id is not null
                    union all select member_id, city_id, -amount_cents from claim where deleted_at is null
                    union all select member_id, city_id, -total_cents from purchase where status = 'COMPLETED' and payment_method = 'BALANCE'
                ) row_cents group by member_id, city_id) t using (member_id, city_id)
                where coalesce(b.balance_cents, 0) <> coalesce(t.total, 0)
                union all
                select 'claim ' || c.id from claim c left join account_entry e on e.claim_id = c.id
                group by c.id having coalesce(sum(e.amount_cents), 0) <> case when c.deleted_at is null then -c.amount_cents else 0 end
                union all
                select 'receipt ' || r.id from receipt r left join account_entry e on e.receipt_id = r.id
                group by r.id having coalesce(sum(e.amount_cents), 0)
                    <> case when r.deleted_at is null and r.member_id is not null then r.amount_cents else 0 end""").getResultList();
    }

    // Balances that are not the sum of the member's ledger rows in that city; must always be empty
    public static List<?> findWrongBalances(EntityManager entityManager) {
        entityManager.flush();
        return entityManager.createNativeQuery("""
                select member_id, city_id from member_balance b
                full join (select member_id, city_id, sum(amount_cents) as total from account_entry group by member_id, city_id) e
                using (member_id, city_id) where coalesce(b.balance_cents, 0) <> coalesce(e.total, 0)""").getResultList();
    }

    // Only the cached balance in the home city, without ledger rows: for tests that just show it
    public static void setBalance(EntityManager entityManager, Member member, long balanceCents) {
        entityManager.flush();
        entityManager.createNativeQuery("insert into member_balance (member_id, city_id, balance_cents) values (:memberId, :cityId, :cents) "
                        + "on conflict (member_id, city_id) do update set balance_cents = excluded.balance_cents")
                .setParameter("memberId", member.getId()).setParameter("cityId", member.getHomeCity().getId())
                .setParameter("cents", balanceCents).executeUpdate();
    }

    // In the first city, like the members made here
    public TrustedDevice trustedDevice(String name, String tokenHash, Member createdBy) {
        return trustedDevice(name, tokenHash, createdBy, firstCity());
    }

    public TrustedDevice trustedDevice(String name, String tokenHash, Member createdBy, City city) {
        TrustedDevice device = new TrustedDevice();
        device.setName(name);
        device.setCity(city);
        device.setTokenHash(tokenHash);
        device.setCreatedBy(createdBy);
        device.setCreatedAt(OffsetDateTime.now());
        return persist(device);
    }

    public void revoke(TrustedDevice device, Member revokedBy) {
        device.setRevokedBy(revokedBy);
        device.setRevokedAt(OffsetDateTime.now());
        entityManager.flush();
    }

    // In the first city, like the members made here
    public Product product(String name, long priceCents, int sortOrder, boolean active) {
        return product(name, priceCents, sortOrder, active, firstCity());
    }

    public Product product(String name, long priceCents, int sortOrder, boolean active, City city) {
        Product product = new Product();
        product.setCity(city);
        product.setName(name);
        product.setStyle("Lager");
        product.setVolumeMl(500);
        product.setPriceCents(priceCents);
        product.setStockQty(0);
        product.setLowStockThreshold(6);
        product.setSortOrder(sortOrder);
        product.setActive(active);
        product.setCreatedAt(OffsetDateTime.now());
        product.setUpdatedAt(OffsetDateTime.now());
        return persist(product);
    }

    private <T> T persist(T entity) {
        entityManager.persist(entity);
        entityManager.flush();
        return entity;
    }

    public City city(String name, boolean active) {
        City city = new City();
        city.setName(name);
        city.setActive(active);
        city.setCreatedAt(OffsetDateTime.now());
        return persist(city);
    }

    private City firstCity() {
        return entityManager
                .createQuery("select c from City c order by c.id", City.class)
                .setMaxResults(1)
                .getSingleResult();
    }

    private MembershipLevel firstLevel() {
        return entityManager
                .createQuery("select l from MembershipLevel l order by l.sortOrder", MembershipLevel.class)
                .setMaxResults(1)
                .getSingleResult();
    }
}
