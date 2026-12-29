package ee.revkassa.controller.admin.member.dto;

import ee.revkassa.persistence.member.MainUnitEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * What the treasurer's rules need to know about a member (B56, docs/LAEKURI-TABEL.md 9).
 */
@Data
public class MemberTreasurerDto implements Serializable {
    // "Perenimi, Eesnimi"
    private String registerName;
    private MainUnitEnum mainUnit;
    private Long conventCityId;
    private String conventCityName;
    private Long residenceCityId;
    private String residenceCityName;
    private Boolean resigned;
    // null although resigned = the date is not known
    private LocalDate resignedOn;
    private Boolean deceased;
    // The last day the exemption holds; 9999-12-31 = no end
    private LocalDate duesExemptUntil;
    private LocalDate repartExemptUntil;
    private String agreement;
    private String comment;
    private Boolean disciplined;
}
