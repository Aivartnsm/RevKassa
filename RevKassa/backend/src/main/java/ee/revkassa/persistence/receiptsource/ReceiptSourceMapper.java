package ee.revkassa.persistence.receiptsource;

import ee.revkassa.controller.admin.receipt.dto.ReceiptSourceDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ReceiptSourceMapper {

    @Mapping(source = "id", target = "sourceId")
    @Mapping(source = "name", target = "name")
    @Mapping(source = "reportGroup", target = "reportGroup")
    @Mapping(source = "active", target = "active")
    ReceiptSourceDto toReceiptSourceDto(ReceiptSource source);

    List<ReceiptSourceDto> toReceiptSourceDtos(List<ReceiptSource> sources);
}
