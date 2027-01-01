package ee.revkassa.controller.admin.repart.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RepartDeleteResponseDto implements Serializable {

    private int deletedCount;
    private long totalCents;
}
