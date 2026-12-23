package ee.revkassa.controller.city.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * An active city a member can choose to buy in when not on a bar tablet.
 */
@Data
public class CityOptionDto implements Serializable {
    private Long cityId;
    private String name;
}
