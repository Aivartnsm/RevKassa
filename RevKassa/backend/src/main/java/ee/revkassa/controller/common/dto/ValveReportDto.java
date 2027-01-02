package ee.revkassa.controller.common.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;

// One watch (valve) report, for the member on watch and for the admin
@Data
public class ValveReportDto implements Serializable {
    private Long reportId;
    private String memberName;
    private String note;
    // null: the beer was not counted
    private Integer productsCounted;
    // How many of them differed from the stock; null also for a report from before B67
    private Integer productsDiffering;
    // null: the cash box was not counted
    private Long cashCountedCents;
    private Long cashExpectedCents;
    // counted − expected; negative = money missing
    private Long cashDifferenceCents;
    private OffsetDateTime createdAt;
}
