package ee.revkassa.controller.admin.receipt.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptsCreateResponseDto implements Serializable {
    // In the order of the request
    private List<Long> receiptIds;
}
