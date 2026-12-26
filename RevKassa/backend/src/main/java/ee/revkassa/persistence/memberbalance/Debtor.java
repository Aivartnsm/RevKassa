package ee.revkassa.persistence.memberbalance;

import ee.revkassa.persistence.member.Member;

// A member who owes the city the query was for; balanceCents is negative
public record Debtor(Member member, Long balanceCents) {
}
