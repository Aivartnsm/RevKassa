package ee.revkassa.testdata;

import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.trusteddevice.TrustedDevice;
import jakarta.persistence.EntityManager;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

import java.time.OffsetDateTime;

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
        member.setFeeExempt(false);
        member.setLevel(firstLevel());
        member.setHomeCity(firstCity());
        member.setCreatedAt(OffsetDateTime.now());
        return persist(member);
    }

    // The balance in the member's home city, read fresh from the database
    public static long balanceOf(EntityManager entityManager, Member member) {
        entityManager.flush();
        return entityManager.createQuery("select coalesce(sum(b.balanceCents), 0) from MemberBalance b "
                        + "where b.id.memberId = :id and b.id.cityId = (select m.homeCity.id from Member m where m.id = :id)", Long.class)
                .setParameter("id", member.getId()).getSingleResult();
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
