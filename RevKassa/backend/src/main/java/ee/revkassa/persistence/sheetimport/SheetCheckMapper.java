package ee.revkassa.persistence.sheetimport;

import ee.revkassa.controller.admin.sheetimport.dto.BarMonthDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckSummaryDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface SheetCheckMapper {

    @Mapping(source = "createdAt", target = "checkedAt")
    @Mapping(source = "createdBy.displayName", target = "checkedBy")
    @Mapping(source = "differenceCount", target = "differenceCount")
    @Mapping(source = "onlyInSheetCount", target = "onlyInSheetCount")
    @Mapping(source = "onlyInAppCount", target = "onlyInAppCount")
    @Mapping(source = "changedCount", target = "changedCount")
    @Mapping(source = "orderCount", target = "orderCount")
    @Mapping(source = "balanceCount", target = "balanceCount")
    @Mapping(source = "monthCount", target = "monthCount")
    @Mapping(source = "barCount", target = "barCount")
    SheetCheckSummaryDto toSheetCheckSummaryDto(SheetCheck sheetCheck);

    List<SheetCheckSummaryDto> toSheetCheckSummaryDtos(List<SheetCheck> sheetChecks);

    @Mapping(source = "memberId", target = "memberId")
    @Mapping(source = "memberName", target = "memberName")
    @Mapping(source = "registerName", target = "registerName")
    @Mapping(source = "month", target = "month")
    @Mapping(source = "amountCents", target = "amountCents")
    BarMonthDto toBarMonthDto(BarMonthRow row);

    List<BarMonthDto> toBarMonthDtos(List<BarMonthRow> rows);
}
