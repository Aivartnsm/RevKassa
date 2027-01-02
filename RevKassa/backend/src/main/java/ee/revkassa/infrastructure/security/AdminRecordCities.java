package ee.revkassa.infrastructure.security;

import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.event.EventRepository;
import ee.revkassa.persistence.invoice.InvoiceRepository;
import ee.revkassa.persistence.membershipcharge.MembershipChargeRepository;
import ee.revkassa.persistence.payment.PaymentRepository;
import ee.revkassa.persistence.product.ProductRepository;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.trusteddevice.TrustedDeviceRepository;
import ee.revkassa.persistence.valvereport.ValveReportRepository;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The city of the record an admin request names in its path, so that nobody reaches another city's payment or event by
 * its id. Found by the path variable's name: a new kind of record with a city needs a line here
 * (AdminPermissionFlowTest fails for an unknown name).
 */
@Component
public class AdminRecordCities {

    // Path variables of records that all cities share, or that are looked up inside a record above them.
    // batchId: RepartService checks the right in the cities of its claims itself
    public static final Set<String> WITHOUT_CITY = Set.of("memberId", "imageId", "libraryImageId", "levelId", "lineId", "sourceId", "batchId");

    private final Map<String, Function<Long, Optional<Long>>> cityIdFinders;

    public AdminRecordCities(PaymentRepository paymentRepository, InvoiceRepository invoiceRepository,
                             MembershipChargeRepository membershipChargeRepository, ProductRepository productRepository,
                             EventRepository eventRepository, TrustedDeviceRepository trustedDeviceRepository,
                             ClaimRepository claimRepository, ReceiptRepository receiptRepository,
                             ValveReportRepository valveReportRepository) {
        this.cityIdFinders = Map.of(
                "paymentId", paymentRepository::findCityId,
                "invoiceId", invoiceRepository::findCityId,
                "chargeId", membershipChargeRepository::findCityId,
                "productId", productRepository::findCityId,
                "eventId", eventRepository::findCityId,
                "deviceId", trustedDeviceRepository::findCityId,
                "claimId", claimRepository::findCityId,
                "receiptId", receiptRepository::findCityId,
                "reportId", valveReportRepository::findCityId);
    }

    public boolean hasCity(String pathVariable) {
        return cityIdFinders.containsKey(pathVariable);
    }

    // Empty = no such record
    public Optional<Long> findCityId(String pathVariable, Long recordId) {
        return cityIdFinders.get(pathVariable).apply(recordId);
    }
}
