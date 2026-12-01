package ee.revkassa.controller.admin.membershipfee.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * The "35€ klubi" fee: this month's amount, the next scheduled change, the history (newest first) and how many
 * active members are in the club.
 */
@Data
public class ClubFeeDto implements Serializable {
    private Long currentAmountCents;
    private MembershipFeeDto upcoming;
    private List<MembershipFeeDto> history;
    private Long memberCount;
}
