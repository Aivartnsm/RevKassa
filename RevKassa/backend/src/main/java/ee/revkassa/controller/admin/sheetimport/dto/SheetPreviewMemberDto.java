package ee.revkassa.controller.admin.sheetimport.dto;

import ee.revkassa.service.SheetCityReasonEnum;
import lombok.Data;

import java.io.Serializable;

@Data
public class SheetPreviewMemberDto implements Serializable {
    // "Perenimi, Eesnimi"
    private String registerName;
    // false = there are rows with this name, but the sheet's register does not have it
    private Boolean inRegister;
    // The account that gets the rows; null = a new member
    private Long memberId;
    private String memberName;
    // null = none, also when the sheet's email cannot be used
    private String email;
    private String levelName;
    private Boolean resigned;
    private Boolean deceased;
    private Long cityId;
    private String cityName;
    private SheetCityReasonEnum cityReason;
    private Integer claimCount;
    private Integer receiptCount;
    // Of the sheet's rows alone: positive = a debt
    private Long owedCents;
}
