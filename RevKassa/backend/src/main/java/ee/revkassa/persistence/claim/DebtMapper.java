package ee.revkassa.persistence.claim;

import ee.revkassa.controller.admin.debt.dto.DebtDto;
import ee.revkassa.controller.admin.debt.dto.OpenBarMonthDto;
import ee.revkassa.controller.admin.debt.dto.OpenClaimDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface DebtMapper {

    @Mapping(source = "memberId", target = "memberId")
    @Mapping(source = "memberName", target = "memberName")
    @Mapping(source = "registerName", target = "registerName")
    @Mapping(source = "levelName", target = "levelName")
    @Mapping(source = "mainUnit", target = "mainUnit")
    @Mapping(source = "conventCityName", target = "conventCityName")
    @Mapping(source = "openClaimCount", target = "openClaimCount")
    @Mapping(source = "owedCents", target = "owedCents")
    @Mapping(source = "overdueCents", target = "overdueCents")
    @Mapping(source = "agreement", target = "agreement")
    @Mapping(source = "comment", target = "comment")
    @Mapping(source = "version", target = "version")
    DebtDto toDebtDto(DebtRow row);

    List<DebtDto> toDebtDtos(List<DebtRow> rows);

    @Mapping(source = "claimId", target = "claimId")
    @Mapping(source = "cityId", target = "cityId")
    @Mapping(source = "cityName", target = "cityName")
    @Mapping(source = "description", target = "description")
    @Mapping(source = "claimDate", target = "claimDate")
    @Mapping(source = "dueDate", target = "dueDate")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "remainingCents", target = "remainingCents")
    @Mapping(source = "status", target = "status")
    OpenClaimDto toOpenClaimDto(OpenClaimRow row);

    List<OpenClaimDto> toOpenClaimDtos(List<OpenClaimRow> rows);

    @Mapping(source = "cityId", target = "cityId")
    @Mapping(source = "cityName", target = "cityName")
    @Mapping(source = "month", target = "month")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "remainingCents", target = "remainingCents")
    @Mapping(source = "status", target = "status")
    OpenBarMonthDto toOpenBarMonthDto(OpenBarMonthRow row);

    List<OpenBarMonthDto> toOpenBarMonthDtos(List<OpenBarMonthRow> rows);
}
