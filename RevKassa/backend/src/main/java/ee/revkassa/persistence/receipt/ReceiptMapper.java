package ee.revkassa.persistence.receipt;

import ee.revkassa.controller.admin.receipt.dto.ReceiptDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ReceiptMapper {

    @Mapping(source = "receiptId", target = "receiptId")
    @Mapping(source = "position", target = "position")
    @Mapping(source = "memberId", target = "memberId")
    @Mapping(source = "memberName", target = "memberName")
    @Mapping(source = "registerName", target = "registerName")
    @Mapping(source = "cityId", target = "cityId")
    @Mapping(source = "cityName", target = "cityName")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "description", target = "description")
    @Mapping(source = "receiptDate", target = "receiptDate")
    @Mapping(source = "runningCents", target = "runningCents")
    @Mapping(source = "unusedCents", target = "unusedCents")
    @Mapping(source = "status", target = "status")
    @Mapping(source = "source", target = "source")
    @Mapping(source = "transactionType", target = "transactionType")
    @Mapping(source = "note", target = "note")
    @Mapping(source = "version", target = "version")
    ReceiptDto toReceiptDto(ReceiptRow row);

    List<ReceiptDto> toReceiptDtos(List<ReceiptRow> rows);
}
