package ee.revkassa.persistence.valvereport;

import ee.revkassa.controller.common.dto.ValveReportDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ValveReportMapper {

    @Mapping(source = "id", target = "reportId")
    @Mapping(source = "member.displayName", target = "memberName")
    @Mapping(source = "note", target = "note")
    @Mapping(source = "productsCounted", target = "productsCounted")
    @Mapping(source = "cashCountedCents", target = "cashCountedCents")
    @Mapping(expression = "java(report.getCashCountedCents() == null ? null : report.getCashCountedCents() - report.getCashExpectedCents())",
            target = "cashDifferenceCents")
    @Mapping(source = "createdAt", target = "createdAt")
    ValveReportDto toValveReportDto(ValveReport report);

    List<ValveReportDto> toValveReportDtos(List<ValveReport> reports);
}
