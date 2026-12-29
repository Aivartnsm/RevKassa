package ee.revkassa.persistence.receipt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ReceiptRepository extends JpaRepository<Receipt, Long> {

    @Query("select r from Receipt r where r.id = :id and r.deletedAt is null")
    Optional<Receipt> findNotDeleted(Long id);

    /**
     * Every receipt with what is still unused of it (docs/LAEKURI-TABEL.md 2 and 11), for each member and city apart, in
     * the order of position: unused = max(0, min(amount, all receipts up to this row - everything claimed)).
     * Receipts of an unknown payer have no claims, so nothing of them is used.
     *
     * @param memberId null = every member and the unknown payers
     * @param cityId   null = every city
     * @param withBar  false = as if there were no purchases, to compare with the treasurer's sheet
     */
    @Query(nativeQuery = true, value = """
            with owed_total as (
                select member_id, city_id, sum(amount_cents) as total
                from (
                    select c.member_id, c.city_id, c.amount_cents from claim c where c.deleted_at is null
                    union all
                    select p.member_id, p.city_id, p.total_cents from purchase p
                    where :withBar and p.status = 'COMPLETED' and p.payment_method = 'BALANCE'
                ) item
                where (cast(:memberId as bigint) is null or member_id = :memberId) and (cast(:cityId as bigint) is null or city_id = :cityId)
                group by member_id, city_id
            ), running_receipt as (
                select r.id, r.member_id, r.city_id, r.position, r.amount_cents,
                       sum(amount_cents) over (partition by member_id, city_id order by position, id) as received
                from receipt r
                where r.deleted_at is null
                  and (cast(:memberId as bigint) is null or r.member_id = :memberId) and (cast(:cityId as bigint) is null or r.city_id = :cityId)
            ), state as (
                select r.*, greatest(0, least(r.amount_cents, r.received - coalesce(t.total, 0))) as unused
                from running_receipt r left join owed_total t on t.member_id = r.member_id and t.city_id = r.city_id
            )
            select s.id as "receiptId", s.member_id as "memberId", s.city_id as "cityId", s.position as "position",
                   s.amount_cents as "amountCents", cast(s.unused as bigint) as "unusedCents",
                   case when s.unused = 0 then 'USED' when s.unused = s.amount_cents then 'PREPAYMENT' else 'PARTLY_USED' end as "status"
            from state s
            order by s.position, s.id""")
    List<ReceiptState> findStates(Long memberId, Long cityId, boolean withBar);
}
