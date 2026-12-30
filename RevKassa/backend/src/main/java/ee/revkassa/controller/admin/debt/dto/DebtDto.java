package ee.revkassa.controller.admin.debt.dto;

import ee.revkassa.persistence.member.MainUnitEnum;
import lombok.Data;

import java.io.Serializable;

@Data
public class DebtDto implements Serializable {
    private Long memberId;
    private String memberName;
    // "Perenimi, Eesnimi"; null = not in the register
    private String registerName;
    private String levelName;
    // null = not set
    private MainUnitEnum mainUnit;
    private String conventCityName;
    // Without the bar, as in the open view of the claims page
    private Long openClaimCount;
    // Positive = debt, negative = prepaid; the bar counts
    private Long owedCents;
    // Claims due before today; the bar has no due date
    private Long overdueCents;
    private String agreement;
    private String comment;
    // The member's, for changing the comment
    private Long version;
}
