package ee.revkassa.controller.admin.dues.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DuesCreateResponseDto implements Serializable {
    private int addedCount;
    private long totalCents;
    // "Lisatud 01.12": the claims' source, by the day they were added
    private String source;
}
