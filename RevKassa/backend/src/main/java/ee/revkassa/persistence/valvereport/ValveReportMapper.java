package ee.revkassa.persistence.valvereport;

import ee.revkassa.controller.common.dto.ValveReportDto;
import ee.revkassa.controller.common.dto.ValveReportLineDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ValveReportMapper {

    @Mapping(source = "id", target = "reportId")
    @Mapping(source = "member.displayName", target = "memberName")
    @Mapping(source = "note", target = "note")
    @Mapping(source = "productsCounted", target = "productsCounted")
    @Mapping(target = "productsDiffering", ignore = true)
    @Mapping(source = "cashCountedCents", target = "cashCountedCents")
    @Mapping(source = "cashExpectedCents", target = "cashExpectedCents")
    @Mapping(expression = "java(report.getCashCountedCents() == null ? null : report.getCashCountedCents() - report.getCashExpectedCents())",
            target = "cashDifferenceCents")
    @Mapping(source = "createdAt", target = "createdAt")
    ValveReportDto toValveReportDto(ValveReport report);

    @Mapping(source = "product.id", target = "productId")
    @Mapping(source = "productName", target = "name")
    @Mapping(source = "expectedQty", target = "expectedQty")
    @Mapping(source = "countedQty", target = "countedQty")
    @Mapping(expression = "java(line.getCountedQty() == null ? null : line.getCountedQty() - line.getExpectedQty())", target = "difference")
    ValveReportLineDto toValveReportLineDto(ValveReportLine line);

    List<ValveReportLineDto> toValveReportLineDtos(List<ValveReportLine> lines);
}
