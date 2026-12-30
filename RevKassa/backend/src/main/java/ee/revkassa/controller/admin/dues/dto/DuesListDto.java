package ee.revkassa.controller.admin.dues.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DuesListDto implements Serializable {
    // The claims' date, and the day they are due
    private LocalDate date;
    private LocalDate dueDate;
    private DuesSettingsDto settings;
    // Members with a membership fee in the month of date already, in the city or its own member; above 0 needs repeatConfirmed
    private long alreadyAddedCount;
    // By register name; also those who pay nothing
    private List<DuesRowDto> rows;
}
