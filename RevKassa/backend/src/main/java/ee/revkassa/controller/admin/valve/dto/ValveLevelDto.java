package ee.revkassa.controller.admin.valve.dto;

import lombok.Data;

import java.io.Serializable;

// A membership level and whether its members may keep watch
@Data
public class ValveLevelDto implements Serializable {
    private Long levelId;
    private String name;
    private Boolean active;
    private Boolean allowed;
}
