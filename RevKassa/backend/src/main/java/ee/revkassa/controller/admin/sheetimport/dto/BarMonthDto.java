package ee.revkassa.controller.admin.sheetimport.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class BarMonthDto implements Serializable {
    private Long memberId;
    private String memberName;
    // null = not in the treasurer's register
    private String registerName;
    // "2026-12"
    private String month;
    private Long amountCents;
}
