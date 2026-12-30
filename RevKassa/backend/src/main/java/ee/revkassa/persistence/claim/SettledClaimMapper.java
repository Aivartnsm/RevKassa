package ee.revkassa.persistence.claim;

import ee.revkassa.controller.admin.income.dto.SettledClaimDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface SettledClaimMapper {

    @Mapping(source = "claimId", target = "claimId")
    @Mapping(source = "description", target = "description")
    @Mapping(source = "claimMonth", target = "claimMonth")
    @Mapping(source = "claimDate", target = "claimDate")
    @Mapping(source = "memberId", target = "memberId")
    @Mapping(source = "memberName", target = "memberName")
    @Mapping(source = "registerName", target = "registerName")
    @Mapping(source = "cityId", target = "cityId")
    @Mapping(source = "cityName", target = "cityName")
    @Mapping(source = "settledOn", target = "settledOn")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "source", target = "source")
    @Mapping(source = "sourceGroup", target = "sourceGroup")
    SettledClaimDto toSettledClaimDto(SettledClaimRow row);

    List<SettledClaimDto> toSettledClaimDtos(List<SettledClaimRow> rows);
}
