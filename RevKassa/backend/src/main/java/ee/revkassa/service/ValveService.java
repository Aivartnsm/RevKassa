package ee.revkassa.service;

import ee.revkassa.controller.admin.stock.dto.StocktakeResultDto;
import ee.revkassa.controller.admin.valve.dto.ValveLevelDto;
import ee.revkassa.controller.admin.valve.dto.ValveLevelsUpdateRequestDto;
import ee.revkassa.controller.admin.valve.dto.ValveReportPageDto;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
    public static final int ADMIN_PAGE_SIZE = 30;
    // Written on the stock and cash rows, so the admin's lists show where a correction came from
    private static final String MOVEMENT_NOTE = "Valve";

    private final ValveLevelRepository valveLevelRepository;
    private final ValveReportRepository valveReportRepository;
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
        return new ValvePageDto(products, cashService.getBalanceCents(city), valveReportMapper.toValveReportDtos(reports));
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
        if (request.getStockLines() != null && !request.getStockLines().isEmpty()) {
            List<StocktakeResultDto> results = stockService.countStock(city, request.getStockLines(), movementNote, member);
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
        auditLogService.record(memberId, AuditEntry.of(AuditActionEnum.VALVE_REPORTED)
                .target(AuditTargetTypeEnum.VALVE_REPORT, report.getId(), member.getDisplayName())
                .details(details)
                .city(city));
        log.info("Valve report saved: reportId={}, memberId={}, cityId={}, productsCounted={}, cashCounted={}",
                report.getId(), memberId, city.getId(), report.getProductsCounted(), report.getCashCountedCents() != null);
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
        City city = cityResolver.getAdminCity(cityId);
        Slice<ValveReport> reports = valveReportRepository.findNewestFirst(city.getId(), PageRequest.of(page, ADMIN_PAGE_SIZE));
        return new ValveReportPageDto(valveReportMapper.toValveReportDtos(reports.getContent()), page, reports.hasNext());
    }

    // ---- helpers ----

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
