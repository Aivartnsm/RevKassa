package ee.revkassa.controller.admin.repart.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RepartCreateResponseDto implements Serializable {

    // To take the whole repart back
    private UUID batchId;
    private int addedCount;
    private long totalCents;
    // "Lisatud 01.12": the claims' source, by the day they were added
    private String source;
}
