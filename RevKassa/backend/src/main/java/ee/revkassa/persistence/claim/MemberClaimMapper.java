package ee.revkassa.persistence.claim;

import ee.revkassa.controller.me.dto.MemberBarMonthDto;
import ee.revkassa.controller.me.dto.MemberClaimDto;
import ee.revkassa.controller.me.dto.MemberReceiptDto;
import ee.revkassa.persistence.receipt.Receipt;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface MemberClaimMapper {

    @Mapping(source = "claimId", target = "claimId")
    @Mapping(source = "description", target = "description")
    @Mapping(source = "claimDate", target = "claimDate")
    @Mapping(source = "dueDate", target = "dueDate")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "remainingCents", target = "remainingCents")
    @Mapping(source = "status", target = "status")
    MemberClaimDto toMemberClaimDto(OpenClaimRow row);

    List<MemberClaimDto> toMemberClaimDtos(List<OpenClaimRow> rows);

    @Mapping(source = "month", target = "month")
    @Mapping(source = "amountCents", target = "amountCents")
    @Mapping(source = "remainingCents", target = "remainingCents")
    @Mapping(source = "status", target = "status")
    MemberBarMonthDto toMemberBarMonthDto(OpenBarMonthRow row);

    List<MemberBarMonthDto> toMemberBarMonthDtos(List<OpenBarMonthRow> rows);

    @Mapping(source = "id", target = "receiptId")
    @Mapping(source = "receiptDate", target = "receiptDate")
    @Mapping(source = "description", target = "description")
    @Mapping(source = "amountCents", target = "amountCents")
    MemberReceiptDto toMemberReceiptDto(Receipt receipt);

    List<MemberReceiptDto> toMemberReceiptDtos(List<Receipt> receipts);
}
