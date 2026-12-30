package ee.revkassa.controller.admin.debt.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CityIbanDto implements Serializable {
    private Long cityId;
    private String cityName;
    // Without spaces; null = not set yet
    private String iban;
}
