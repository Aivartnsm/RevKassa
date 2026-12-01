package ee.revkassa.controller.admin.log.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

// One page of the activity log, newest first
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogPageDto implements Serializable {
    private List<AuditLogDto> entries;
    private Integer page;
    private Boolean hasNext;
}
