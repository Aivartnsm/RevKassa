package ee.revkassa.controller.admin.city.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * active = false hides the city from new choices; its members and data keep it.
 */
@Data
public class CityUpdateRequestDto implements Serializable {

    @NotBlank
    @Size(max = CityCreateRequestDto.MAX_NAME_LENGTH)
    private String name;

    @NotNull
    private Boolean active;
}
