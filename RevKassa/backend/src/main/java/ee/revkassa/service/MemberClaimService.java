package ee.revkassa.service;

import ee.revkassa.controller.me.dto.MemberBarMonthDto;
import ee.revkassa.controller.me.dto.MemberCityClaimsDto;
import ee.revkassa.controller.me.dto.MemberClaimDto;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.MemberClaimMapper;
import ee.revkassa.persistence.memberbalance.CityBalance;
import ee.revkassa.persistence.memberbalance.MemberBalanceRepository;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * What a member themselves sees of their claims and receipts (B64), city by city: each city is owed and paid apart. The
 * treasurer's comments are never here.
 */
@Service
@RequiredArgsConstructor
public class MemberClaimService {

    static final int MAX_RECEIPTS = 20;

    private final MemberBalanceRepository memberBalanceRepository;
    private final ClaimRepository claimRepository;
    private final ReceiptRepository receiptRepository;
    private final MemberClaimMapper memberClaimMapper;

    /**
     * Every city the member has had a claim, a purchase or a receipt in, by name.
     */
    @Transactional(readOnly = true)
    public List<MemberCityClaimsDto> getMemberClaims(Long memberId) {
        return memberBalanceRepository.findMemberBalances(memberId).stream()
                .map(balance -> createCityClaims(memberId, balance))
                .toList();
    }

    private MemberCityClaimsDto createCityClaims(Long memberId, CityBalance balance) {
        Long cityId = balance.city().getId();
        List<MemberClaimDto> claims = memberClaimMapper.toMemberClaimDtos(claimRepository.findOpenClaims(memberId, cityId, true));
        List<MemberBarMonthDto> barMonths = memberClaimMapper.toMemberBarMonthDtos(claimRepository.findOpenBarMonths(memberId, cityId, true));
        long remainingCents = claims.stream().mapToLong(MemberClaimDto::getRemainingCents).sum()
                + barMonths.stream().mapToLong(MemberBarMonthDto::getRemainingCents).sum();
        MemberCityClaimsDto dto = new MemberCityClaimsDto();
        dto.setCityId(cityId);
        dto.setCityName(balance.city().getName());
        dto.setBalanceCents(balance.balanceCents());
        dto.setCreditCents(remainingCents - Math.max(0, -balance.balanceCents()));
        dto.setClaims(claims);
        dto.setBarMonths(barMonths);
        dto.setReceipts(memberClaimMapper.toMemberReceiptDtos(receiptRepository.findNewestOfMember(memberId, cityId, Limit.of(MAX_RECEIPTS))));
        return dto;
    }
}
