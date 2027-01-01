package ee.revkassa.service;

import ee.revkassa.controller.admin.sheetimport.dto.SheetImportRequestDto;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.sheetimport.SheetImportRepository;
import ee.revkassa.testdata.SheetFile;
import ee.revkassa.testdata.TestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/**
 * Real transactions (no test transaction): when the very last step of the import fails, nothing of it is saved and the
 * rows already in the app are where they were.
 */
@SpringBootTest
@Import(TestData.class)
class SheetImportRollbackTest {

    @Autowired
    private SheetImportService sheetImportService;
    @Autowired
    private SheetImportRepository sheetImportRepository;
    @MockitoBean
    private AuditLogService auditLogService;
    @Autowired
    private TestData testData;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private TransactionTemplate transactionTemplate;

    private Long adminId;

    @BeforeEach
    void createAdmin() {
        adminId = transactionTemplate.execute(status -> testData.member("import-rollback@example.org", "import-rollback-pin").getId());
    }

    @AfterEach
    void removeAdmin() {
        transactionTemplate.executeWithoutResult(status -> entityManager.remove(entityManager.find(Member.class, adminId)));
    }

    @Test
    void failureAtTheEnd_savesNothing() {
        assumeTrue(sheetImportRepository.count() == 0, "The sheet is already imported in this database");
        byte[] file = new SheetFile().toBytes();
        SheetImportRequestDto request = new SheetImportRequestDto();
        request.setFileHash(sheetImportService.preview(file).getFileHash());
        request.setMembers(List.of());
        List<?> before = savedRows();
        doThrow(new IllegalStateException("log")).when(auditLogService).record(any(), any());

        assertThatThrownBy(() -> sheetImportService.importSheet(file, request, adminId)).hasMessage("log");

        assertThat(savedRows()).isEqualTo(before);
        assertThat(sheetImportRepository.count()).isZero();
    }

    private List<?> savedRows() {
        return transactionTemplate.execute(status -> entityManager.createNativeQuery("""
                select 'claim ' || id || ' ' || position from claim union all select 'receipt ' || id || ' ' || position from receipt
                union all select 'purchase ' || id || ' ' || position from purchase union all select 'member ' || id from member
                union all select 'entry ' || id from account_entry
                union all select 'balance ' || member_id || ' ' || city_id || ' ' || balance_cents from member_balance
                order by 1""").getResultList());
    }
}
