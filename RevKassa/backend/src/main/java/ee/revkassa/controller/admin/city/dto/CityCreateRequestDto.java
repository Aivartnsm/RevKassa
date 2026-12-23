package ee.revkassa.controller.admin.city.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * A new city is active.
 */
@Data
public class CityCreateRequestDto implements Serializable {

    public static final int MAX_NAME_LENGTH = 50;

    @NotBlank
    @Size(max = MAX_NAME_LENGTH)
    private String name;
}
