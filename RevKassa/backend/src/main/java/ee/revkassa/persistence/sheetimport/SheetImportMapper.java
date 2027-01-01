package ee.revkassa.persistence.sheetimport;

import ee.revkassa.controller.admin.sheetimport.dto.SheetImportDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface SheetImportMapper {

    @Mapping(constant = "true", target = "imported")
    @Mapping(source = "createdAt", target = "importedAt")
    @Mapping(source = "createdBy.displayName", target = "importedBy")
    @Mapping(source = "memberCount", target = "memberCount")
    @Mapping(source = "claimCount", target = "claimCount")
    @Mapping(source = "receiptCount", target = "receiptCount")
    @Mapping(source = "differenceCount", target = "differenceCount")
    @Mapping(source = "parallelEndedAt", target = "parallelEndedAt")
    @Mapping(source = "parallelEndedBy.displayName", target = "parallelEndedBy")
    SheetImportDto toSheetImportDto(SheetImport sheetImport);
}
