package ee.revkassa.service;

import ee.revkassa.controller.admin.stock.dto.StocktakeResultDto;
import ee.revkassa.controller.admin.valve.dto.ValveLevelDto;
import ee.revkassa.controller.admin.valve.dto.ValveLevelsUpdateRequestDto;
import ee.revkassa.controller.common.dto.ValveReportDetailDto;
import ee.revkassa.controller.common.dto.ValveReportDto;
import ee.revkassa.controller.common.dto.ValveReportPageDto;
import ee.revkassa.controller.valve.dto.ValvePageDto;
import ee.revkassa.controller.valve.dto.ValveProductDto;
import ee.revkassa.controller.valve.dto.ValveReportCreateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.infrastructure.security.LoginSessionService;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.membershiplevel.MembershipLevelRepository;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.product.ProductRepository;
import ee.revkassa.persistence.valvelevel.ValveLevel;
import ee.revkassa.persistence.valvelevel.ValveLevelId;
import ee.revkassa.persistence.valvelevel.ValveLevelRepository;
import ee.revkassa.persistence.valvereport.ValveReport;
import ee.revkassa.persistence.valvereport.ValveReportDifferences;
import ee.revkassa.persistence.valvereport.ValveReportLine;
import ee.revkassa.persistence.valvereport.ValveReportLineRepository;
import ee.revkassa.persistence.valvereport.ValveReportMapper;
import ee.revkassa.persistence.valvereport.ValveReportRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeping watch (valve): members of the levels chosen for the city, and admins, leave notes for the next watch and may
 * count the beer and the cash box. All of it is of the city the member is in (the tablet's on a bar tablet). The counts
 * apply at once, like an admin's stocktake and cash count. Also with a PIN on the bar tablet, where the session then
 * lasts 30 minutes instead of 1 while the member is on the valve page.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ValveService {

    public static final int RECENT_REPORTS = 10;
    public static final int PAGE_SIZE = 30;
    // Written on the stock and cash rows, so the admin's lists show where a correction came from
    private static final String MOVEMENT_NOTE = "Valve";

    private final ValveLevelRepository valveLevelRepository;
    private final ValveReportRepository valveReportRepository;
    private final ValveReportLineRepository valveReportLineRepository;
    private final ValveReportMapper valveReportMapper;
    private final MemberRepository memberRepository;
    private final MembershipLevelRepository membershipLevelRepository;
    private final ProductRepository productRepository;
    private final StockService stockService;
    private final CashService cashService;
    private final AuditLogService auditLogService;
    private final LoginSessionService loginSessionService;
    private final CityResolver cityResolver;
    private final Clock clock;

    /**
     * Read fresh, like the admin role: a member moved to another level loses the valve page at once.
     */
    @Transactional(readOnly = true)
    public boolean isAllowed(Member member, City city) {
        return member.getActive() && (member.getRole() == MemberRoleEnum.ADMIN
                || valveLevelRepository.existsById(new ValveLevelId(city.getId(), member.getLevel().getId())));
    }

    // ---- member on watch ----

    @Transactional(readOnly = true)
    public ValvePageDto getValve(Long memberId, String deviceToken, Long cityId) {
        Member member = getValidMemberBy(memberId);
        City city = getValidWatchCity(member, deviceToken, cityId);
        List<ValveProductDto> products = productRepository.findActiveProducts(city.getId()).stream()
                .map(ValveService::toValveProductDto)
                .toList();
        List<ValveReport> reports = valveReportRepository.findNewestFirst(city.getId(), PageRequest.of(0, RECENT_REPORTS))
                .getContent();
        return new ValvePageDto(products, cashService.getBalanceCents(city), toValveReportDtos(reports));
    }

    /**
     * Everything or nothing: the beer count, the cash count, the report and its log line in one transaction.
     * Read the page again afterwards (getValve): in this transaction the loaded products still have the old stock.
     */
    @Transactional
    public void createReport(Long memberId, String deviceToken, Long cityId, ValveReportCreateRequestDto request) {
        Member member = getValidMemberBy(memberId);
        City city = getValidWatchCity(member, deviceToken, cityId);
        String note = blankToNull(request.getNote());
        String movementNote = note == null ? MOVEMENT_NOTE : MOVEMENT_NOTE + ": " + note;
        ValveReport report = new ValveReport();
        report.setMember(member);
        report.setCity(city);
        report.setNote(note);
        AuditDetails details = new AuditDetails().add("märkused", note);
        List<StocktakeResultDto> results = List.of();
        if (request.getStockLines() != null && !request.getStockLines().isEmpty()) {
            results = stockService.countStock(city, request.getStockLines(), movementNote, member);
            report.setProductsCounted(results.size());
            details.addText(StockService.describeStocktake(results).build());
        }
        if (request.getCashCountedCents() != null) {
            long expectedCents = cashService.countBox(city, request.getCashCountedCents(), movementNote, member);
            report.setCashCountedCents(request.getCashCountedCents());
            report.setCashExpectedCents(expectedCents);
            details.addText("kassa: " + CashService.describeCount(expectedCents, request.getCashCountedCents()).build());
        }
        report.setCreatedAt(OffsetDateTime.now(clock));
        valveReportRepository.save(report);
        saveLines(report, results);
        auditLogService.record(memberId, AuditEntry.of(AuditActionEnum.VALVE_REPORTED)
                .target(AuditTargetTypeEnum.VALVE_REPORT, report.getId(), member.getDisplayName())
                .details(details)
                .city(city));
        log.info("Valve report saved: reportId={}, memberId={}, cityId={}, productsCounted={}, cashCounted={}",
                report.getId(), memberId, city.getId(), report.getProductsCounted(), report.getCashCountedCents() != null);
    }

    // Past reports of the city the member watches in
    @Transactional(readOnly = true)
    public ValveReportPageDto getWatchReports(Long memberId, String deviceToken, Long cityId, int page) {
        return getReports(getValidWatchCity(getValidMemberBy(memberId), deviceToken, cityId), page);
    }

    @Transactional(readOnly = true)
    public ValveReportDetailDto getWatchReport(Long memberId, String deviceToken, Long cityId, Long reportId) {
        City city = getValidWatchCity(getValidMemberBy(memberId), deviceToken, cityId);
        return toDetailDto(valveReportRepository.findInCity(reportId, city.getId())
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND)));
    }

    /**
     * The member opened the valve page: a PIN session lasts 30 minutes now. A password session already does.
     */
    @Transactional(readOnly = true)
    public void startWatch(MemberPrincipal principal, String deviceToken, Long cityId, HttpServletRequest request) {
        getValidWatchCity(getValidMemberBy(principal.memberId()), deviceToken, cityId);
        if (principal.loginMethod() == LoginMethodEnum.PIN) {
            loginSessionService.changeTimeout(request, LoginSessionService.VALVE_SESSION_TIMEOUT);
        }
    }

    // Leaving the valve page: a PIN session is back to 1 minute. Anyone may, it only shortens their own session
    public void endWatch(MemberPrincipal principal, HttpServletRequest request) {
        if (principal.loginMethod() == LoginMethodEnum.PIN) {
            loginSessionService.changeTimeout(request, LoginSessionService.PIN_SESSION_TIMEOUT);
        }
    }

    // ---- admin ----

    @Transactional(readOnly = true)
    public List<ValveLevelDto> getLevels(Long cityId) {
        return getLevels(cityResolver.getAdminCity(cityId));
    }

    @Transactional
    public List<ValveLevelDto> saveLevels(Long cityId, ValveLevelsUpdateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        List<Long> levelIds = request.getLevelIds().stream().distinct().toList();
        List<MembershipLevel> levels = membershipLevelRepository.findAllById(levelIds);
        if (levels.size() != levelIds.size()) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
        valveLevelRepository.deleteByCity(city.getId());
        valveLevelRepository.saveAll(levelIds.stream().map(levelId -> new ValveLevel(city.getId(), levelId)).toList());
        String names = levels.stream().map(MembershipLevel::getName).sorted().reduce((a, b) -> a + ", " + b).orElse("ainult adminid");
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.VALVE_LEVELS_SAVED)
                .details(new AuditDetails().add("tasemed", names))
                .city(city));
        log.info("Valve levels saved: cityId={}, levelIds={}, adminId={}", city.getId(), levelIds, adminId);
        return getLevels(city);
    }

    @Transactional(readOnly = true)
    public ValveReportPageDto getReports(Long cityId, int page) {
        return getReports(cityResolver.getAdminCity(cityId), page);
    }

    @Transactional(readOnly = true)
    public ValveReportDetailDto getReport(Long reportId) {
        return toDetailDto(valveReportRepository.findById(reportId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND)));
    }

    // ---- helpers ----

    /**
     * The whole valve page as it was: the counted products with the stock before the count, the others as not counted.
     * Nothing when no product was counted.
     */
    private void saveLines(ValveReport report, List<StocktakeResultDto> results) {
        if (results.isEmpty()) {
            return;
        }
        Map<Long, StocktakeResultDto> counted = new LinkedHashMap<>();
        results.forEach(result -> counted.put(result.getProductId(), result));
        List<ValveReportLine> lines = new ArrayList<>();
        for (Product product : productRepository.findActiveProducts(report.getCity().getId())) {
            StocktakeResultDto result = counted.remove(product.getId());
            lines.add(result == null
                    ? toLine(report, lines.size(), product, product.getName(), product.getStockQty(), null)
                    : toLine(report, lines.size(), result));
        }
        // Hidden by an admin while the member was counting
        counted.values().forEach(result -> lines.add(toLine(report, lines.size(), result)));
        valveReportLineRepository.saveAll(lines);
    }

    private ValveReportLine toLine(ValveReport report, int position, StocktakeResultDto result) {
        return toLine(report, position, productRepository.getReferenceById(result.getProductId()), result.getName(),
                result.getPreviousStockQty(), result.getCountedQty());
    }

    private static ValveReportLine toLine(ValveReport report, int position, Product product, String name, int expectedQty, Integer countedQty) {
        ValveReportLine line = new ValveReportLine();
        line.setValveReport(report);
        line.setPosition(position);
        line.setProduct(product);
        line.setProductName(name);
        line.setExpectedQty(expectedQty);
        line.setCountedQty(countedQty);
        return line;
    }

    private ValveReportPageDto getReports(City city, int page) {
        Slice<ValveReport> reports = valveReportRepository.findNewestFirst(city.getId(), PageRequest.of(page, PAGE_SIZE));
        return new ValveReportPageDto(toValveReportDtos(reports.getContent()), page, reports.hasNext());
    }

    private ValveReportDetailDto toDetailDto(ValveReport report) {
        return new ValveReportDetailDto(toValveReportDtos(List.of(report)).getFirst(),
                valveReportMapper.toValveReportLineDtos(valveReportLineRepository.findLinesOf(report.getId())));
    }

    private List<ValveReportDto> toValveReportDtos(List<ValveReport> reports) {
        Map<Long, Long> differing = valveReportLineRepository.countDifferences(reports.stream().map(ValveReport::getId).toList()).stream()
                .collect(Collectors.toMap(ValveReportDifferences::reportId, ValveReportDifferences::productsDiffering));
        return reports.stream().map(report -> {
            ValveReportDto dto = valveReportMapper.toValveReportDto(report);
            Long productsDiffering = differing.get(report.getId());
            dto.setProductsDiffering(productsDiffering == null ? null : productsDiffering.intValue());
            return dto;
        }).toList();
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // The city the member is in, if they may keep watch there
    private City getValidWatchCity(Member member, String deviceToken, Long cityId) {
        City city = cityResolver.getMemberCity(member, deviceToken, cityId);
        if (!isAllowed(member, city)) {
            throw new ForbiddenException(Error.VALVE_NOT_ALLOWED);
        }
        return city;
    }

    private List<ValveLevelDto> getLevels(City city) {
        Set<Long> allowed = new HashSet<>(valveLevelRepository.findLevelIds(city.getId()));
        return membershipLevelRepository.findAllLevels().stream()
                .map(level -> toValveLevelDto(level, allowed.contains(level.getId())))
                .toList();
    }

    private static ValveProductDto toValveProductDto(Product product) {
        ValveProductDto dto = new ValveProductDto();
        dto.setProductId(product.getId());
        dto.setName(product.getName());
        dto.setStyle(product.getStyle());
        dto.setStockQty(product.getStockQty());
        return dto;
    }

    private static ValveLevelDto toValveLevelDto(MembershipLevel level, boolean allowed) {
        ValveLevelDto dto = new ValveLevelDto();
        dto.setLevelId(level.getId());
        dto.setName(level.getName());
        dto.setActive(level.getActive());
        dto.setAllowed(allowed);
        return dto;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
