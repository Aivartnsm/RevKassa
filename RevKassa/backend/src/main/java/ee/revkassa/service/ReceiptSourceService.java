package ee.revkassa.service;

import ee.revkassa.controller.admin.receipt.dto.ReceiptSourceDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptSourceRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import ee.revkassa.persistence.receiptsource.ReceiptSource;
import ee.revkassa.persistence.receiptsource.ReceiptSourceMapper;
import ee.revkassa.persistence.receiptsource.ReceiptSourceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The sources the treasurer chooses from for a receipt, shared by all cities. Receipts keep the name as text and the
 * monthly report groups them by it, so a used source keeps its name (another case is fine); it is never deleted, only
 * switched off.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReceiptSourceService {

    private final ReceiptSourceRepository receiptSourceRepository;
    private final ReceiptRepository receiptRepository;
    private final ReceiptSourceMapper receiptSourceMapper;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<ReceiptSourceDto> getSources() {
        return receiptSourceMapper.toReceiptSourceDtos(receiptSourceRepository.findAllSources());
    }

    /**
     * @return the name as it is written in the list
     */
    @Transactional(readOnly = true)
    public String getValidActiveSourceNameBy(String name) {
        return receiptSourceRepository.findByName(name)
                .filter(ReceiptSource::getActive)
                .map(ReceiptSource::getName)
                .orElseThrow(() -> new ForbiddenException(Error.RECEIPT_SOURCE_NOT_ACTIVE));
    }

    @Transactional
    public ReceiptSourceDto createSource(ReceiptSourceRequestDto request, Long adminId) {
        String name = request.getName().strip();
        validateNameFree(name, null);
        ReceiptSource source = new ReceiptSource();
        source.setName(name);
        source.setReportGroup(request.getReportGroup());
        source.setActive(request.getActive());
        receiptSourceRepository.save(source);
        recordInAuditLog(AuditActionEnum.RECEIPT_SOURCE_CREATED, source, adminId, new AuditDetails()
                .add("rühm", groupText(source.getReportGroup())));
        log.info("Receipt source created: sourceId={}, adminId={}", source.getId(), adminId);
        return receiptSourceMapper.toReceiptSourceDto(source);
    }

    @Transactional
    public ReceiptSourceDto updateSource(Long sourceId, ReceiptSourceRequestDto request, Long adminId) {
        ReceiptSource source = getValidSourceBy(sourceId);
        String name = request.getName().strip();
        validateNameFree(name, sourceId);
        if (!name.equalsIgnoreCase(source.getName()) && receiptRepository.isSourceUsed(source.getName())) {
            throw new ForbiddenException(Error.RECEIPT_SOURCE_IN_USE);
        }
        AuditDetails changes = new AuditDetails()
                .change("nimi", source.getName(), name)
                .change("rühm", groupText(source.getReportGroup()), groupText(request.getReportGroup()))
                .change("aktiivne", source.getActive(), request.getActive());
        source.setName(name);
        source.setReportGroup(request.getReportGroup());
        source.setActive(request.getActive());
        recordInAuditLog(AuditActionEnum.RECEIPT_SOURCE_UPDATED, source, adminId, changes);
        log.info("Receipt source updated: sourceId={}, active={}, adminId={}", sourceId, source.getActive(), adminId);
        return receiptSourceMapper.toReceiptSourceDto(source);
    }

    // Case does not matter, like the unique index on lower(name)
    private void validateNameFree(String name, Long ownSourceId) {
        receiptSourceRepository.findByName(name)
                .filter(other -> !other.getId().equals(ownSourceId))
                .ifPresent(other -> {
                    throw new ForbiddenException(Error.RECEIPT_SOURCE_NAME_TAKEN);
                });
    }

    private static String groupText(ReceiptGroupEnum group) {
        return switch (group) {
            case SWED_TARTU -> "Swed Tartu";
            case SWED_TALLINN -> "Swed Tallinn";
            case OTHER -> "Muu";
        };
    }

    private void recordInAuditLog(AuditActionEnum action, ReceiptSource source, Long adminId, AuditDetails details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.RECEIPT_SOURCE, source.getId(), source.getName())
                .details(details));
    }

    private ReceiptSource getValidSourceBy(Long sourceId) {
        return receiptSourceRepository.findById(sourceId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }
}
