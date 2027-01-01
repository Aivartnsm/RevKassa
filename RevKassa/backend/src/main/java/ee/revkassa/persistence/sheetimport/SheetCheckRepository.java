package ee.revkassa.persistence.sheetimport;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SheetCheckRepository extends JpaRepository<SheetCheck, Long> {

    @Query("select c from SheetCheck c join fetch c.createdBy order by c.id desc")
    List<SheetCheck> findNewest(Limit limit);

    // By the register name. Undone purchases and those paid in cash are not on anyone's balance
    @Query(nativeQuery = true, value = """
            select m.id as "memberId", m.display_name as "memberName", m.register_name as "registerName", b.month as "month",
                   cast(b.amount as bigint) as "amountCents"
            from (
                select p.member_id, to_char(p.created_at at time zone 'Europe/Tallinn', 'YYYY-MM') as month, sum(p.total_cents) as amount
                from purchase p
                where p.status = 'COMPLETED' and p.payment_method = 'BALANCE'
                group by p.member_id, to_char(p.created_at at time zone 'Europe/Tallinn', 'YYYY-MM')
            ) b
            join member m on m.id = b.member_id
            where b.amount <> 0 and (cast(:month as text) is null or b.month = :month)
            order by lower(coalesce(m.register_name, m.display_name)), m.id, b.month""")
    List<BarMonthRow> findBarMonths(String month);
}
