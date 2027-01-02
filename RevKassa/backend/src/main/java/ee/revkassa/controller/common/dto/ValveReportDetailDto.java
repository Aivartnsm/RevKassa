package ee.revkassa.controller.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

// A past valve report with its beer count. No lines: the beer was not counted, or the report is from before B67
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ValveReportDetailDto implements Serializable {
    private ValveReportDto report;
    private List<ValveReportLineDto> lines;
}
