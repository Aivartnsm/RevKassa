package ee.revkassa.controller.admin.log.dto;

import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditCategoryEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import lombok.Data;

import java.io.Serializable;
import java.time.OffsetDateTime;

@Data
public class AuditLogDto implements Serializable {
    private Long logId;
    private OffsetDateTime createdAt;
    // null actor: the system, or an unknown person for LOGIN_FAILED
    private Long actorId;
    private String actorName;
    private LoginMethodEnum loginMethod;
    private AuditCategoryEnum category;
    private AuditActionEnum action;
    private AuditTargetTypeEnum targetType;
    private Long targetId;
    private String targetName;
    // In Estonian, ready to show, e.g. "hind 2,50 € → 2,80 €"
    private String details;
}
