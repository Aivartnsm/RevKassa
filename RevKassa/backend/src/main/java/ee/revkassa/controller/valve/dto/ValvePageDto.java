package ee.revkassa.controller.valve.dto;

import ee.revkassa.controller.common.dto.ValveReportDto;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

// The valve page: what to count, what should be in the cash box, and the latest reports with their notes
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ValvePageDto implements Serializable {
    private List<ValveProductDto> products;
    private Long cashBalanceCents;
    private List<ValveReportDto> recentReports;
}
