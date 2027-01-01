package ee.revkassa.controller.admin.repart.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RepartPreviewDto implements Serializable {

    // To send back when the list is added: the same list cannot be added twice
    private UUID batchId;
    private LocalDate date;
    private LocalDate dueDate;
    // The city's own members who are not on the list only because it is not known where they live
    private long withoutResidenceCount;
    // By register name
    private List<RepartRowDto> rows;
}
