package ee.revkassa.controller.admin.city.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * A city for the admin's city list. memberCount counts the active members whose home city it is.
 */
@Data
public class CityDto implements Serializable {
    private Long cityId;
    private String name;
    private Boolean active;
    private Long memberCount;
}
