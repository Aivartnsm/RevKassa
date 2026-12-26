package ee.revkassa.controller.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// A member's balance in one city, paid to that city's IBAN. Negative = debt
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CityBalanceDto implements Serializable {
    private Long cityId;
    private String cityName;
    private Long balanceCents;
}
