package ee.revkassa.persistence.auditlog;

import ee.revkassa.controller.admin.log.dto.AuditLogDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface AuditLogMapper {

    @Mapping(source = "id", target = "logId")
    @Mapping(source = "createdAt", target = "createdAt")
    @Mapping(source = "actor.id", target = "actorId")
    @Mapping(source = "actorName", target = "actorName")
    @Mapping(source = "loginMethod", target = "loginMethod")
    @Mapping(source = "category", target = "category")
    @Mapping(source = "action", target = "action")
    @Mapping(source = "targetType", target = "targetType")
    @Mapping(source = "targetId", target = "targetId")
    @Mapping(source = "targetName", target = "targetName")
    @Mapping(source = "details", target = "details")
    AuditLogDto toAuditLogDto(AuditLog auditLog);

    List<AuditLogDto> toAuditLogDtos(List<AuditLog> auditLogs);
}
