package ee.revkassa.persistence.claim;

import ee.revkassa.controller.admin.claim.dto.ClaimDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ClaimMapper {

    @Mapping(source = "claimId", target = "claimId")
    @Mapping(source = "position", target = "position")
    @Mapping(source = "memberId", target = "memberId")
    @Mapping(source = "memberName", target = "memberName")
    @Mapping(source = "registerName", target = "registerName")
    @Mapping(source = "cityId", target = "cityId")
    @Mapping(source = "cityName", target = "cityName")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "description", target = "description")
    @Mapping(source = "claimDate", target = "claimDate")
    @Mapping(source = "dueDate", target = "dueDate")
    @Mapping(source = "runningCents", target = "runningCents")
    @Mapping(source = "remainingCents", target = "remainingCents")
    @Mapping(source = "status", target = "status")
    @Mapping(source = "settledOn", target = "settledOn")
    @Mapping(source = "source", target = "source")
    @Mapping(source = "transactionType", target = "transactionType")
    @Mapping(source = "note", target = "note")
    @Mapping(source = "type", target = "type")
    @Mapping(source = "version", target = "version")
    ClaimDto toClaimDto(ClaimRow row);

    List<ClaimDto> toClaimDtos(List<ClaimRow> rows);
}
