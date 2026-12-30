package ee.revkassa.controller.admin.dues.dto;

import ee.revkassa.service.DuesReasonEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class DuesRowDto implements Serializable {
    private Long memberId;
    private String memberName;
    // "Perenimi, Eesnimi"; null = not in the register
    private String registerName;
    private String levelName;
    // The member's account is switched on; the fee does not depend on it
    private Boolean active;
    // 0 = is not added, see reason
    private long amountCents;
    private String description;
    // null = pays
    private DuesReasonEnum reason;
    // The last day of the exemption, 9999-12-31 = no end; only with EXEMPT
    private LocalDate exemptUntil;
    // Has a membership fee in the month already
    private boolean alreadyAdded;
}
