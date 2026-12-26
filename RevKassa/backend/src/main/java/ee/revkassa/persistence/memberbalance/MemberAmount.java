package ee.revkassa.persistence.memberbalance;

// A member's balance in the city the query was for
public record MemberAmount(Long memberId, Long balanceCents) {
}
