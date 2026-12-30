package ee.revkassa.service;

import ee.revkassa.controller.admin.income.dto.ClaimNameIncomeDto;
import ee.revkassa.controller.admin.income.dto.IncomeTotalsDto;
import ee.revkassa.controller.admin.income.dto.MonthIncomeDto;
import ee.revkassa.controller.admin.income.dto.MonthlyIncomeDto;
import ee.revkassa.controller.admin.income.dto.SourceIncomeDto;
import ee.revkassa.infrastructure.config.ClockConfig;
import ee.revkassa.persistence.claim.ClaimRepository;
import ee.revkassa.persistence.claim.SettledClaimMapper;
import ee.revkassa.persistence.claim.SettledClaimRow;
import ee.revkassa.persistence.claim.SettledMonthRow;
import ee.revkassa.persistence.purchase.PurchaseRepository;
import ee.revkassa.persistence.receipt.ReceiptMonthRow;
import ee.revkassa.persistence.receipt.ReceiptRepository;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The treasurer's monthly report (docs/LAEKURI-TABEL.md 6): claims by the month they were fully settled in, next to the
 * receipts of the same month.
 */
@Service
@RequiredArgsConstructor
public class MonthlyIncomeService {

    private static final int RECENT_MONTHS = 20;

    private final ClaimRepository claimRepository;
    private final ReceiptRepository receiptRepository;
    private final PurchaseRepository purchaseRepository;
    private final CityResolver cityResolver;
    private final SettledClaimMapper settledClaimMapper;
    private final Clock clock;

    /**
     * @param month  null = the newest one with something settled, or this month when there is none
     * @param source null = all
     * @param cityId null = every city
     */
    @Transactional(readOnly = true)
    public MonthlyIncomeDto getMonthlyIncome(YearMonth month, ReceiptGroupEnum source, Long cityId, boolean withBar) {
        if (cityId != null) {
            cityResolver.getValidCityBy(cityId);
        }
        List<SettledMonthRow> settledMonths = claimRepository.findSettledMonths(null, cityId, withBar);
        List<ReceiptMonthRow> receiptMonths = receiptRepository.findMonths(cityId);
        YearMonth shownMonth = month != null ? month : findNewestMonth(settledMonths);
        List<SettledClaimRow> monthClaims = claimRepository.findSettledClaims(null, cityId, withBar, shownMonth.atDay(1),
                shownMonth.plusMonths(1).atDay(1));
        List<SettledClaimRow> shownClaims = ofSource(monthClaims, source);
        IncomeTotalsDto totals = toTotals(shownClaims, sumReceived(receiptMonths, shownMonth.toString(), source));
        return new MonthlyIncomeDto(
                shownMonth.toString(),
                source,
                settledMonths.stream().map(SettledMonthRow::getMonth).toList(),
                totals,
                purchaseRepository.sumCash(cityId, startOf(shownMonth), startOf(shownMonth.plusMonths(1))),
                toClaimNames(shownClaims, totals.getSettledCents()),
                toRecentMonths(settledMonths, receiptMonths),
                toSources(monthClaims, receiptMonths, shownMonth),
                settledClaimMapper.toSettledClaimDtos(shownClaims));
    }

    // They come the newest first
    private YearMonth findNewestMonth(List<SettledMonthRow> settledMonths) {
        return settledMonths.isEmpty() ? YearMonth.now(clock) : YearMonth.parse(settledMonths.getFirst().getMonth());
    }

    private static List<SettledClaimRow> ofSource(List<SettledClaimRow> claims, ReceiptGroupEnum source) {
        return claims.stream().filter(claim -> source == null || claim.getSourceGroup() == source).toList();
    }

    private static IncomeTotalsDto toTotals(List<SettledClaimRow> claims, long receivedCents) {
        return toTotals(sumSettled(claims), receivedCents, claims.size());
    }

    private static IncomeTotalsDto toTotals(long settledCents, long receivedCents, long settledCount) {
        return new IncomeTotalsDto(settledCents, receivedCents, receivedCents - settledCents, settledCount);
    }

    private static long sumSettled(List<SettledClaimRow> claims) {
        return claims.stream().mapToLong(SettledClaimRow::getAmountCents).sum();
    }

    private static long sumReceived(List<ReceiptMonthRow> receiptMonths, String month, ReceiptGroupEnum source) {
        return receiptMonths.stream()
                .filter(row -> row.getMonth().equals(month) && (source == null || row.getSourceGroup() == source))
                .mapToLong(ReceiptMonthRow::getReceivedCents).sum();
    }

    // The month begins at midnight club time
    private static OffsetDateTime startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(ClockConfig.APP_ZONE).toOffsetDateTime();
    }

    private static List<ClaimNameIncomeDto> toClaimNames(List<SettledClaimRow> claims, long totalCents) {
        Map<String, List<SettledClaimRow>> claimsByName = claims.stream().collect(Collectors.groupingBy(SettledClaimRow::getDescription));
        return claimsByName.entrySet().stream()
                .map(entry -> toClaimName(entry.getKey(), entry.getValue(), totalCents))
                .sorted(Comparator.comparingLong(ClaimNameIncomeDto::getSettledCents).reversed()
                        .thenComparing(ClaimNameIncomeDto::getDescription))
                .toList();
    }

    private static ClaimNameIncomeDto toClaimName(String description, List<SettledClaimRow> claims, long totalCents) {
        long settledCents = sumSettled(claims);
        return new ClaimNameIncomeDto(description, claims.size(), settledCents, totalCents == 0 ? 0 : (double) settledCents / totalCents);
    }

    private static List<MonthIncomeDto> toRecentMonths(List<SettledMonthRow> settledMonths, List<ReceiptMonthRow> receiptMonths) {
        return settledMonths.stream()
                .limit(RECENT_MONTHS)
                .map(row -> new MonthIncomeDto(row.getMonth(),
                        toTotals(row.getSettledCents(), sumReceived(receiptMonths, row.getMonth(), null), row.getSettledCount())))
                .toList();
    }

    private static List<SourceIncomeDto> toSources(List<SettledClaimRow> monthClaims, List<ReceiptMonthRow> receiptMonths, YearMonth month) {
        return Arrays.stream(ReceiptGroupEnum.values())
                .map(source -> new SourceIncomeDto(source,
                        toTotals(ofSource(monthClaims, source), sumReceived(receiptMonths, month.toString(), source))))
                .toList();
    }
}
