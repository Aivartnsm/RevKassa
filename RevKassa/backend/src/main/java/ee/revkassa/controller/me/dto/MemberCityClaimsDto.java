package ee.revkassa.controller.me.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * What a member owes one city: the remaining amounts of claims and bar months less creditCents are the debt.
 */
@Data
public class MemberCityClaimsDto implements Serializable {
    private Long cityId;
    private String cityName;
    // Negative = debt, as everywhere a member sees it
    private Long balanceCents;
    // How much claims with a negative amount make the debt smaller; usually 0
    private Long creditCents;
    // Not fully covered ones, in the order receipts cover them
    private List<MemberClaimDto> claims;
    // Not fully covered ones, the oldest month first
    private List<MemberBarMonthDto> barMonths;
    // The newest ones; all of them are in the balance history
    private List<MemberReceiptDto> receipts;
}
