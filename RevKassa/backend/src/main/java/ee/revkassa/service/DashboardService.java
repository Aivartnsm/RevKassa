package ee.revkassa.service;

import ee.revkassa.controller.admin.dashboard.dto.DashboardDto;
import ee.revkassa.controller.admin.dashboard.dto.RecentPurchaseDto;
import ee.revkassa.controller.admin.dashboard.dto.StockCheckStatusEnum;
import ee.revkassa.controller.admin.dashboard.dto.StockToCheckDto;
import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.DebtTotal;
import ee.revkassa.persistence.member.MemberMapper;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.payment.PaymentRepository;
import ee.revkassa.persistence.payment.PaymentTotal;
import ee.revkassa.persistence.product.ProductMapper;
import ee.revkassa.persistence.product.ProductRepository;
import ee.revkassa.persistence.purchase.Purchase;
import ee.revkassa.persistence.purchase.PurchaseRepository;
import ee.revkassa.persistence.purchaseline.PurchaseLine;
import ee.revkassa.persistence.purchaseline.PurchaseLineMapper;
import ee.revkassa.persistence.purchaseline.PurchaseLineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The admin's overview: what needs attention (debts, payments to confirm, stock to refill or count) and the month's
 * best sellers. Payments, stock, best sellers, events and recent purchases are one city's; debts are still
 * all cities' together. Every figure is computed by the database from the cached balance and stock columns.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    public static final int LARGEST_DEBTS = 5;
    public static final int TOP_PRODUCTS = 5;
    public static final int UPCOMING_EVENTS = 3;
    public static final int RECENT_PURCHASES = 10;

    private final MemberRepository memberRepository;
    private final MemberMapper memberMapper;
    private final PaymentRepository paymentRepository;
    private final ProductRepository productRepository;
    private final ProductMapper productMapper;
    private final PurchaseRepository purchaseRepository;
    private final PurchaseLineRepository purchaseLineRepository;
    private final PurchaseLineMapper purchaseLineMapper;
    private final EventService eventService;
    private final CityResolver cityResolver;
    private final Clock clock;

    @Transactional(readOnly = true)
    public DashboardDto getDashboard(Long cityId) {
        City city = cityResolver.getAdminCity(cityId);
        DashboardDto dto = new DashboardDto();
        addDebts(dto);
        addPendingPayments(city, dto);
        addStockToCheck(city, dto);
        addTopProductsOf(YearMonth.now(clock), city, dto);
        dto.setUpcomingEvents(eventService.getUpcomingEvents(city, UPCOMING_EVENTS));
        addRecentPurchases(city, dto);
        return dto;
    }

    private void addDebts(DashboardDto dto) {
        DebtTotal debts = memberRepository.findDebtTotal();
        dto.setOpenDebtCents(debts.owedCents());
        dto.setDebtorCount(debts.debtorCount());
        dto.setLargestDebts(memberMapper.toDebtorDtos(
                memberRepository.findLargestDebtors(PageRequest.of(0, LARGEST_DEBTS))));
    }

    private void addPendingPayments(City city, DashboardDto dto) {
        PaymentTotal pending = paymentRepository.findPendingTotal(city.getId());
        dto.setPendingPaymentCount(pending.count());
        dto.setPendingPaymentCents(pending.amountCents());
    }

    private void addStockToCheck(City city, DashboardDto dto) {
        List<StockToCheckDto> stockToCheck = productMapper.toStockToCheckDtos(productRepository.findStockToCheck(city.getId()));
        dto.setStockToCheck(stockToCheck);
        dto.setLowStockCount(countWith(stockToCheck, StockCheckStatusEnum.LOW));
        dto.setNegativeStockCount(countWith(stockToCheck, StockCheckStatusEnum.NEGATIVE));
    }

    private static long countWith(List<StockToCheckDto> stockToCheck, StockCheckStatusEnum status) {
        return stockToCheck.stream().filter(product -> product.getStatus() == status).count();
    }

    // The month runs from midnight on the 1st to midnight on the next 1st, club time
    private void addTopProductsOf(YearMonth month, City city, DashboardDto dto) {
        dto.setMonth(month);
        dto.setTopProducts(purchaseLineMapper.toTopProductDtos(purchaseLineRepository.findTopSellers(
                city.getId(), startOf(month), startOf(month.plusMonths(1)), PageRequest.of(0, TOP_PRODUCTS))));
    }

    private void addRecentPurchases(City city, DashboardDto dto) {
        List<Purchase> purchases = purchaseRepository.findRecent(city.getId(), PageRequest.of(0, RECENT_PURCHASES));
        Map<Long, List<PurchaseLine>> linesByPurchaseId = purchases.isEmpty() ? Map.of()
                : purchaseLineRepository.findAllByPurchaseIds(purchases.stream().map(Purchase::getId).toList()).stream()
                .collect(Collectors.groupingBy(line -> line.getPurchase().getId()));
        dto.setRecentPurchases(purchases.stream()
                .map(purchase -> toRecentPurchaseDto(purchase, linesByPurchaseId.getOrDefault(purchase.getId(), List.of())))
                .toList());
    }

    private RecentPurchaseDto toRecentPurchaseDto(Purchase purchase, List<PurchaseLine> lines) {
        RecentPurchaseDto dto = new RecentPurchaseDto();
        dto.setPurchaseId(purchase.getId());
        dto.setCreatedAt(purchase.getCreatedAt());
        dto.setMemberId(purchase.getMember().getId());
        dto.setMemberName(purchase.getMember().getDisplayName());
        dto.setStatus(purchase.getStatus());
        dto.setTotalCents(purchase.getTotalCents());
        dto.setPaymentMethod(purchase.getPaymentMethod());
        dto.setLines(purchaseLineMapper.toPurchaseLineDtos(lines));
        return dto;
    }

    private static OffsetDateTime startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(ClockConfig.APP_ZONE).toOffsetDateTime();
    }
}
