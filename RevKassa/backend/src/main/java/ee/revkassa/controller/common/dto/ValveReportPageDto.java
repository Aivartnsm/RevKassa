package ee.revkassa.controller.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ValveReportPageDto implements Serializable {
    private List<ValveReportDto> reports;
    private Integer page;
    private Boolean hasNext;
}
