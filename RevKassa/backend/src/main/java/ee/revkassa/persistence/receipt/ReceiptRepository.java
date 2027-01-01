package ee.revkassa.persistence.receipt;

import ee.revkassa.persistence.sheetimport.LedgerRow;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReceiptRepository extends JpaRepository<Receipt, Long> {

    // Every receipt with what is still unused of it; findStates tells how. Parameters: memberId, cityId, withBar
    String STATES = """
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
            ), used as (
                select s.*, case when s.unused = 0 then 'USED' when s.unused = s.amount_cents then 'PREPAYMENT' else 'PARTLY_USED' end as status
                from state s
            )
            """;

    @Query("select r from Receipt r where r.id = :id and r.deletedAt is null")
    Optional<Receipt> findNotDeleted(Long id);

    @Query("select r.city.id from Receipt r where r.id = :id and r.deletedAt is null")
    Optional<Long> findCityId(Long id);

    @Query("select r from Receipt r where r.deletedAt is null and r.member.id in :memberIds order by r.position")
    List<Receipt> findOfMembers(Collection<Long> memberIds);

    // One member's in one city, the newest first
    @Query("select r from Receipt r where r.deletedAt is null and r.member.id = :memberId and r.city.id = :cityId "
            + "order by r.receiptDate desc, r.position desc")
    List<Receipt> findNewestOfMember(Long memberId, Long cityId, Limit limit);

    // All of them, to compare with the treasurer's sheet
    @Query("select new ee.revkassa.persistence.sheetimport.LedgerRow(r.id, r.version, r.member.id, r.city.id, r.position, r.amountCents, r.description, "
            + "r.receiptDate, null, r.source, r.transactionType, r.note) from Receipt r where r.deletedAt is null order by r.position")
    List<LedgerRow> findLedgerRows();

    // Deleted receipts too: they keep the source's name for the history
    @Query("select count(r) > 0 from Receipt r where lower(r.source) = lower(:source)")
    boolean isSourceUsed(String source);

    /**
     * Every receipt with what is still unused of it (docs/LAEKURI-TABEL.md 2 and 11), for each member and city apart, in
     * the order of position: unused = max(0, min(amount, all receipts up to this row - everything claimed)).
     * Receipts of an unknown payer have no claims, so nothing of them is used.
     *
     * @param memberId null = every member and the unknown payers
     * @param cityId   null = every city
     * @param withBar  false = as if there were no purchases, to compare with the treasurer's sheet
     */
    @Query(nativeQuery = true, value = STATES + """
            select s.id as "receiptId", s.member_id as "memberId", s.city_id as "cityId", s.position as "position",
                   s.amount_cents as "amountCents", cast(s.unused as bigint) as "unusedCents", s.status as "status"
            from used s
            order by s.position, s.id""")
    List<ReceiptState> findStates(Long memberId, Long cityId, boolean withBar);

    /**
     * One page of receipts, the bar counted in what is used of them; the filters work as in ClaimRepository.findRows.
     * Receipts of an unknown payer are not one payer's, so they have no running total.
     *
     * @param unknownPayerOnly receipts without a member
     * @param sort             a ReceiptSortEnum name; equal rows by position
     */
    @Query(nativeQuery = true, value = STATES + """
            select r.id as "receiptId", s.position as "position", m.id as "memberId", m.display_name as "memberName",
                   m.register_name as "registerName", t.id as "cityId", t.name as "cityName", r.amount_cents as "amountCents",
                   r.description as "description", r.receipt_date as "receiptDate",
                   case when m.id is not null then cast(s.received as bigint) end as "runningCents",
                   cast(s.unused as bigint) as "unusedCents", s.status as "status", r.source as "source",
                   r.transaction_type as "transactionType", r.note as "note", r.version as "version"
            from used s
            join receipt r on r.id = s.id
            left join member m on m.id = r.member_id
            join city t on t.id = r.city_id
            cross join lateral (
                select case cast(:sort as text) when 'MEMBER' then lower(coalesce(m.register_name, m.display_name))
                           when 'DESCRIPTION' then lower(r.description) when 'SOURCE' then lower(r.source) end as text_key,
                       case cast(:sort as text) when 'AMOUNT' then r.amount_cents when 'UNUSED' then s.unused end as number_key,
                       case cast(:sort as text) when 'RECEIPT_DATE' then r.receipt_date end as date_key
            ) k
            where (cast(:receiptId as bigint) is null or r.id = :receiptId)
              and (not :unknownPayerOnly or r.member_id is null)
              and (cast(:status as text) is null or s.status = :status)
              and (cast(:from as date) is null or r.receipt_date >= :from)
              and (cast(:until as date) is null or r.receipt_date < :until)
              and (cast(:source as text) is null or lower(r.source) = lower(:source))
              and (cast(:pattern as text) is null or lower(concat_ws(chr(10), m.display_name, m.register_name, r.description, r.source,
                   r.transaction_type, r.note)) like :pattern escape '\\')
            order by case when not :descending then k.text_key end, case when :descending then k.text_key end desc nulls last,
                     case when not :descending then k.number_key end, case when :descending then k.number_key end desc nulls last,
                     case when not :descending then k.date_key end, case when :descending then k.date_key end desc nulls last,
                     case when :descending then -s.position else s.position end
            limit :limit offset :offset""")
    List<ReceiptRow> findRows(Long receiptId, Long memberId, Long cityId, boolean withBar, boolean unknownPayerOnly, String status,
                              LocalDate from, LocalDate until, String source, String pattern, String sort, boolean descending, int limit, long offset);

    // Unknown payers' too; a source that is not in the list counts as OTHER
    @Query(nativeQuery = true, value = """
            select to_char(r.receipt_date, 'YYYY-MM') as "month", coalesce(g.report_group, 'OTHER') as "sourceGroup",
                   cast(sum(r.amount_cents) as bigint) as "receivedCents"
            from receipt r
            left join receipt_source g on lower(g.name) = lower(r.source)
            where r.deleted_at is null and (cast(:cityId as bigint) is null or r.city_id = :cityId)
            group by to_char(r.receipt_date, 'YYYY-MM'), coalesce(g.report_group, 'OTHER')""")
    List<ReceiptMonthRow> findMonths(Long cityId);
}
