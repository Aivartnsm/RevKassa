package ee.revkassa.persistence.claim;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    // Every claim and bar purchase with what is left of it; findStates tells how. Parameters: memberId, cityId, withBar
    String STATES = """
            with item as (
                select c.id as claim_id, cast(null as bigint) as purchase_id, c.member_id, c.city_id, c.position, c.amount_cents, c.claim_date as item_date
                from claim c
                where c.deleted_at is null
                  and (cast(:memberId as bigint) is null or c.member_id = :memberId) and (cast(:cityId as bigint) is null or c.city_id = :cityId)
                union all
                select null, p.id, p.member_id, p.city_id, p.position, p.total_cents, cast(p.created_at at time zone 'Europe/Tallinn' as date)
                from purchase p
                where :withBar and p.status = 'COMPLETED' and p.payment_method = 'BALANCE'
                  and (cast(:memberId as bigint) is null or p.member_id = :memberId) and (cast(:cityId as bigint) is null or p.city_id = :cityId)
            ), running_item as (
                select i.*, sum(amount_cents) over (partition by member_id, city_id order by position, claim_id, purchase_id) as owed
                from item i
            ), running_receipt as (
                select r.id, r.member_id, r.city_id, r.position, r.receipt_date,
                       sum(amount_cents) over (partition by member_id, city_id order by position, id) as received
                from receipt r
                where r.deleted_at is null and r.member_id is not null
                  and (cast(:memberId as bigint) is null or r.member_id = :memberId) and (cast(:cityId as bigint) is null or r.city_id = :cityId)
            ), reached_receipt as (
                select r.*, max(received) over (partition by member_id, city_id order by position, id) as reached,
                       max(received) over (partition by member_id, city_id order by position, id rows between unbounded preceding and 1 preceding) as before
                from running_receipt r
            ), received_total as (
                select r.member_id, r.city_id, sum(r.amount_cents) as total
                from receipt r where r.deleted_at is null and r.member_id is not null
                group by r.member_id, r.city_id
            ), state as (
                select i.*, greatest(0, least(i.amount_cents, i.owed - coalesce(t.total, 0))) as remaining
                from running_item i left join received_total t on t.member_id = i.member_id and t.city_id = i.city_id
            ), settled as (
                select s.*, case when s.remaining = 0 then 'SETTLED' when s.remaining = s.amount_cents then 'OPEN' else 'PARTLY_SETTLED' end as status,
                       case when s.remaining = 0 then greatest(s.item_date, r.receipt_date) end as settled_on
                from state s
                left join reached_receipt r on r.member_id = s.member_id and r.city_id = s.city_id
                    and s.owed <= r.reached and (r.before is null or s.owed > r.before)
            )
            """;

    @Query("select c from Claim c where c.id = :id and c.deletedAt is null")
    Optional<Claim> findNotDeleted(Long id);

    @Query("select c.city.id from Claim c where c.id = :id and c.deletedAt is null")
    Optional<Long> findCityId(Long id);

    // The claim a charged monthly fee made; empty when the treasurer deleted it or moved it to another member or city
    @Query("select c from Claim c where c.deletedAt is null and exists (select e.id from AccountEntry e "
            + "where e.claim = c and e.membershipCharge.id = :membershipChargeId and e.member = c.member and e.city = c.city) "
            + "order by c.position desc limit 1")
    Optional<Claim> findByMembershipCharge(Long membershipChargeId);

    // The same for a charged event fee; the newest one, as joining again after removal makes a new claim
    @Query("select c from Claim c where c.deletedAt is null and exists (select e.id from AccountEntry e "
            + "where e.claim = c and e.eventParticipant.id = :eventParticipantId and e.member = c.member and e.city = c.city) "
            + "order by c.position desc limit 1")
    Optional<Claim> findByEventParticipant(Long eventParticipantId);

    /**
     * Every claim and bar purchase with what is left of it (docs/LAEKURI-TABEL.md 1, 4 and 11), for each member and
     * city apart, in the order of position:
     * remaining = max(0, min(amount, all amounts up to this row - all receipts)).
     * Settled on the day of the first receipt whose running total reaches this row's running total, or on the claim's
     * own date when that is later or there is no such receipt. A negative receipt can lower the running total, so the
     * search uses its highest value so far (reached): each value falls into one receipt's range (before, reached].
     * Undone purchases and purchases paid in cash never count.
     *
     * @param memberId null = every member
     * @param cityId   null = every city
     * @param withBar  false = as if there were no purchases, to compare with the treasurer's sheet
     */
    @Query(nativeQuery = true, value = STATES + """
            select s.claim_id as "claimId", s.purchase_id as "purchaseId", s.member_id as "memberId", s.city_id as "cityId",
                   s.position as "position", s.amount_cents as "amountCents", cast(s.remaining as bigint) as "remainingCents",
                   s.status as "status", s.settled_on as "settledOn"
            from settled s
            order by s.position, s.claim_id, s.purchase_id""")
    List<ClaimState> findStates(Long memberId, Long cityId, boolean withBar);

    /**
     * One page of the treasurer's claims, the bar counted in what is left of them. A null filter is off. What is left is
     * worked out before the filters, so they never change it.
     *
     * @param openOnly    something is left and the member has not resigned
     * @param from        first claim date
     * @param until       the day after the last claim date
     * @param pattern     lower-case "%text%" over the names and texts, with \ as the escape character
     * @param sort        a ClaimSortEnum name; equal rows by position
     */
    @Query(nativeQuery = true, value = STATES + """
            select c.id as "claimId", s.position as "position", m.id as "memberId", m.display_name as "memberName",
                   m.register_name as "registerName", t.id as "cityId", t.name as "cityName", c.amount_cents as "amountCents",
                   c.description as "description", c.claim_date as "claimDate", c.due_date as "dueDate",
                   cast(s.owed as bigint) as "runningCents", cast(s.remaining as bigint) as "remainingCents", s.status as "status",
                   s.settled_on as "settledOn", c.source as "source", c.note as "note", c.type as "type", c.version as "version"
            from settled s
            join claim c on c.id = s.claim_id
            join member m on m.id = c.member_id
            join city t on t.id = c.city_id
            cross join lateral (
                select case cast(:sort as text) when 'MEMBER' then lower(coalesce(m.register_name, m.display_name))
                           when 'DESCRIPTION' then lower(c.description) when 'SOURCE' then lower(c.source) end as text_key,
                       case cast(:sort as text) when 'AMOUNT' then c.amount_cents when 'REMAINING' then s.remaining end as number_key,
                       case cast(:sort as text) when 'CLAIM_DATE' then c.claim_date when 'DUE_DATE' then c.due_date
                           when 'SETTLED_ON' then s.settled_on end as date_key
            ) k
            where (cast(:claimId as bigint) is null or c.id = :claimId)
              and (not :openOnly or (s.remaining > 0 and not m.resigned))
              and (cast(:status as text) is null or s.status = :status)
              and (cast(:from as date) is null or c.claim_date >= :from)
              and (cast(:until as date) is null or c.claim_date < :until)
              and (cast(:source as text) is null or lower(c.source) = lower(:source))
              and (cast(:pattern as text) is null
                   or lower(concat_ws(chr(10), m.display_name, m.register_name, c.description, c.source, c.note)) like :pattern escape '\\')
            order by case when not :descending then k.text_key end, case when :descending then k.text_key end desc nulls last,
                     case when not :descending then k.number_key end, case when :descending then k.number_key end desc nulls last,
                     case when not :descending then k.date_key end, case when :descending then k.date_key end desc nulls last,
                     case when cast(:sort as text) = 'DESCRIPTION' then s.settled_on end,
                     case when :descending then -s.position else s.position end
            limit :limit offset :offset""")
    List<ClaimRow> findRows(Long claimId, Long memberId, Long cityId, boolean withBar, boolean openOnly, String status, LocalDate from,
                            LocalDate until, String source, String pattern, String sort, boolean descending, int limit, long offset);
}
