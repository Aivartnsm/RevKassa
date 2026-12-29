package ee.revkassa.persistence.claim;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    @Query("select c from Claim c where c.id = :id and c.deletedAt is null")
    Optional<Claim> findNotDeleted(Long id);

    // The claim a charged monthly fee made; at most one is not deleted
    @Query("select c from Claim c where c.deletedAt is null "
            + "and c.id in (select e.claim.id from AccountEntry e where e.membershipCharge.id = :membershipChargeId)")
    Optional<Claim> findByMembershipCharge(Long membershipChargeId);

    // The claim a charged event fee made; at most one is not deleted (joining again after removal makes a new one)
    @Query("select c from Claim c where c.deletedAt is null "
            + "and c.id in (select e.claim.id from AccountEntry e where e.eventParticipant.id = :eventParticipantId)")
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
    @Query(nativeQuery = true, value = """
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
            )
            select s.claim_id as "claimId", s.purchase_id as "purchaseId", s.member_id as "memberId", s.city_id as "cityId",
                   s.position as "position", s.amount_cents as "amountCents", cast(s.remaining as bigint) as "remainingCents",
                   case when s.remaining = 0 then 'SETTLED' when s.remaining = s.amount_cents then 'OPEN' else 'PARTLY_SETTLED' end as "status",
                   case when s.remaining = 0 then greatest(s.item_date, r.receipt_date) end as "settledOn"
            from state s
            left join reached_receipt r on r.member_id = s.member_id and r.city_id = s.city_id
                and s.owed <= r.reached and (r.before is null or s.owed > r.before)
            order by s.position, s.claim_id, s.purchase_id""")
    List<ClaimState> findStates(Long memberId, Long cityId, boolean withBar);
}
