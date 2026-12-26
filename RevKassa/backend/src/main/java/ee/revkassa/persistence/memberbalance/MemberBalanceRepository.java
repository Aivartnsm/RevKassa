package ee.revkassa.persistence.memberbalance;

import ee.revkassa.persistence.member.DebtTotal;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MemberBalanceRepository extends JpaRepository<MemberBalance, MemberBalanceId> {

    // One statement, so parallel purchases and payments cannot overwrite each other, also when both are the member's
    // first in the city
    @Modifying(flushAutomatically = true)
    @Query(nativeQuery = true, value = """
            insert into member_balance (member_id, city_id, balance_cents) values (:memberId, :cityId, :amountCents)
            on conflict (member_id, city_id)
            do update set balance_cents = member_balance.balance_cents + excluded.balance_cents""")
    void add(Long memberId, Long cityId, long amountCents);

    // 0 when the member has no rows in the city
    @Query("select coalesce(sum(b.balanceCents), 0) from MemberBalance b "
            + "where b.id.memberId = :memberId and b.id.cityId = :cityId")
    long findBalanceCents(Long memberId, Long cityId);

    // Every city the member has ever had a ledger row in
    @Query("select new ee.revkassa.persistence.memberbalance.CityBalance(c, b.balanceCents) "
            + "from MemberBalance b join b.city c where b.id.memberId = :memberId order by lower(c.name), c.id")
    List<CityBalance> findMemberBalances(Long memberId);

    // Members without rows in the city are missing from the result
    @Query("select new ee.revkassa.persistence.memberbalance.MemberAmount(b.id.memberId, b.balanceCents) "
            + "from MemberBalance b where b.id.cityId = :cityId")
    List<MemberAmount> findCityBalances(Long cityId);

    // Also inactive members: a former member's debt is still owed
    @Query("select new ee.revkassa.persistence.member.DebtTotal(count(b), -sum(b.balanceCents)) "
            + "from MemberBalance b where b.id.cityId = :cityId and b.balanceCents < 0")
    DebtTotal findDebtTotal(Long cityId);

    // Largest debt first, inactive members too
    @Query("select new ee.revkassa.persistence.memberbalance.Debtor(m, b.balanceCents) "
            + "from MemberBalance b join b.member m where b.id.cityId = :cityId and b.balanceCents < 0 "
            + "order by b.balanceCents, m.id")
    List<Debtor> findDebtors(Long cityId, Pageable pageable);
}
