package ee.revkassa.persistence.receiptsource;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReceiptSourceRepository extends JpaRepository<ReceiptSource, Long> {
}
