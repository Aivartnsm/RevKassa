package ee.revkassa.controller.admin.cash.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * The cash box: what should be in it now and its movements, newest first, a page at a time.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CashPageDto implements Serializable {
    private Long balanceCents;
    private List<CashMovementDto> movements;
    private Integer page;
    private Boolean hasNext;
}
