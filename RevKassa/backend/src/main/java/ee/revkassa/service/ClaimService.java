package ee.revkassa.service;

import ee.revkassa.infrastructure.config.RevkassaProperties;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.claim.Claim;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.ClaimTypeEnum;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The treasurer's claims. Every change posts the difference to the ledger in the same transaction, so the balance
 * follows; a change of 0 € posts nothing. A new claim goes last in the order, also with an earlier date, and changing a
 * claim keeps its place. Deleting keeps the row, but it counts nowhere any more.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClaimService {

    private static final String CHANGED = "muudetud";
    private static final String DELETED = "kustutatud";

    private final ClaimRepository claimRepository;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AccountService accountService;
    private final RevkassaProperties properties;
    private final Clock clock;

    /**
     * @param batchId the same for claims added together, otherwise null
     * @return the new claim's id
     */
    @Transactional
    public Long addClaim(ClaimData data, ClaimTypeEnum type, UUID batchId, Long adminId) {
        Member admin = getValidMemberBy(adminId);
        Claim claim = new Claim();
        fill(claim, data);
        claim.setType(type);
        claim.setBatchId(batchId);
        claim.setCreatedBy(admin);
        claim.setCreatedAt(OffsetDateTime.now(clock));
        claimRepository.save(claim);
        post(claim, -claim.getAmountCents(), null, admin);
        log.info("Claim added: claimId={}, memberId={}, cityId={}, type={}, adminId={}", claim.getId(), data.memberId(),
                data.cityId(), type, adminId);
        return claim.getId();
    }

    /**
     * May also move the claim to another member or city: then both balances change.
     */
    @Transactional
    public void updateClaim(Long claimId, Long version, ClaimData data, Long adminId) {
        Claim claim = getValidClaimBy(claimId, version);
        Member admin = getValidMemberBy(adminId);
        long oldAmountCents = claim.getAmountCents();
        if (isOf(claim, data)) {
            fill(claim, data);
            post(claim, oldAmountCents - data.amountCents(), CHANGED, admin);
        } else {
            post(claim, oldAmountCents, CHANGED, admin);
            fill(claim, data);
            post(claim, -data.amountCents(), CHANGED, admin);
        }
        log.info("Claim changed: claimId={}, memberId={}, cityId={}, adminId={}", claimId, data.memberId(), data.cityId(), adminId);
    }

    @Transactional
    public void deleteClaim(Long claimId, Long version, Long adminId) {
        Claim claim = getValidClaimBy(claimId, version);
        Member admin = getValidMemberBy(adminId);
        claim.setDeletedAt(OffsetDateTime.now(clock));
        claim.setDeletedBy(admin);
        post(claim, claim.getAmountCents(), DELETED, admin);
        log.info("Claim deleted: claimId={}, memberId={}, adminId={}", claimId, claim.getMember().getId(), adminId);
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private void fill(Claim claim, ClaimData data) {
        City city = cityResolver.getValidCityBy(data.cityId());
        claim.setMember(getValidMemberBy(data.memberId()));
        claim.setCity(city);
        claim.setAmountCents(data.amountCents());
        claim.setDescription(data.description());
        claim.setClaimDate(data.claimDate());
        claim.setDueDate(data.dueDate() != null ? data.dueDate() : data.claimDate().plusDays(properties.claim().dueDays()));
        claim.setSource(data.source());
        claim.setNote(data.note());
    }

    // The amount is the balance's change: negative = the member owes more
    private void post(Claim claim, long amountCents, String note, Member admin) {
        if (amountCents != 0) {
            accountService.post(AccountPosting.claim(claim, amountCents, note, admin));
        }
    }

    // JPA checks the version it loaded itself; this compares the version the treasurer's form was loaded with
    private Claim getValidClaimBy(Long claimId, Long version) {
        Claim claim = claimRepository.findNotDeleted(claimId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
        if (!claim.getVersion().equals(version)) {
            throw new ObjectOptimisticLockingFailureException(Claim.class, claimId);
        }
        return claim;
    }

    private static boolean isOf(Claim claim, ClaimData data) {
        return claim.getMember().getId().equals(data.memberId()) && claim.getCity().getId().equals(data.cityId());
    }
}
