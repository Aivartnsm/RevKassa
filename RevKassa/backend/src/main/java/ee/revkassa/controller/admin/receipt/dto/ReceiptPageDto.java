package ee.revkassa.controller.admin.receipt.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

// One page of the treasurer's receipts
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptPageDto implements Serializable {
    private List<ReceiptDto> receipts;
    private Integer page;
    private Boolean hasNext;
}
