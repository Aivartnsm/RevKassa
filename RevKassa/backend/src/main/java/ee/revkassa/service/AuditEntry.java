package ee.revkassa.service;

import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.member.Member;
import lombok.Getter;

/**
 * One activity log line before it is written: the action, what it was done to and the details.
 * Who did it is given to {@link AuditLogService#record}.
 */
@Getter
public final class AuditEntry {

    private final AuditActionEnum action;
    private AuditTargetTypeEnum targetType;
    private Long targetId;
    private String targetName;
    private String details;

    private AuditEntry(AuditActionEnum action) {
        this.action = action;
    }

    public static AuditEntry of(AuditActionEnum action) {
        return new AuditEntry(action);
    }

    public AuditEntry target(AuditTargetTypeEnum type, Long id, String name) {
        this.targetType = type;
        this.targetId = id;
        this.targetName = name;
        return this;
    }

    public AuditEntry member(Member member) {
        return target(AuditTargetTypeEnum.MEMBER, member.getId(), member.getDisplayName());
    }

    public AuditEntry details(AuditDetails details) {
        this.details = details.build();
        return this;
    }

    public AuditEntry details(String details) {
        this.details = details;
        return this;
    }
}
