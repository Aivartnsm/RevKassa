package ee.revkassa.controller.admin.membershipfee.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.YearMonth;
import java.util.List;

/**
 * A month's fees that the app charged by itself until B61, by member name, with totals: charged = still owed as fees, waived = cancelled.
 */
@Data
public class MonthChargesDto implements Serializable {
    private YearMonth month;
    // Every month with charges in the city, the newest first
    private List<YearMonth> months;
    private List<MembershipChargeDto> charges;
    private long chargedCount;
    private long chargedTotalCents;
    private long waivedCount;
    private long waivedTotalCents;
}
