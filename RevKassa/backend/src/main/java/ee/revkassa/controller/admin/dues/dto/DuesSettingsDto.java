package ee.revkassa.controller.admin.dues.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DuesSettingsDto implements Serializable {
    private Long duesCents;
    // For the 30-klubi
    private Long clubDuesCents;
    private Long version;
}
