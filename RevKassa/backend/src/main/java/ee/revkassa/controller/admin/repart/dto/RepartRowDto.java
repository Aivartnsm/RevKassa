package ee.revkassa.controller.admin.repart.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class RepartRowDto implements Serializable {

    private Long memberId;
    private String memberName;
    // "Perenimi, Eesnimi"; null = not in the register
    private String registerName;
    private String levelName;
    // The member's account is switched on; the repart does not depend on it
    private Boolean active;
    // 0 = in the 30-klubi, otherwise by the level
    private int sharePercent;
    private long amountCents;
    private String description;
}
