package ee.revkassa.controller.valve;

import ee.revkassa.controller.common.CityParam;
import ee.revkassa.controller.common.dto.ValveReportDetailDto;
import ee.revkassa.controller.common.dto.ValveReportPageDto;
import ee.revkassa.controller.valve.dto.ValvePageDto;
import ee.revkassa.controller.valve.dto.ValveReportCreateRequestDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.service.ValveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/valve")
@RequiredArgsConstructor
public class ValveController {

    private static final int MAX_PAGE = 10_000;

    private final ValveService valveService;

    @GetMapping
    @Operation(summary = "The valve page: products to count, what should be in the cash box, the latest reports",
            description = "The city's active products with their expected stock, its cash box balance and its last "
                    + ValveService.RECENT_REPORTS + " valve reports with notes, newest first. For members of the "
                    + "levels the admin chose for the city, and admins; also with a PIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to keep watch (161), city not active (164)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValvePageDto getValve(
            @Parameter(description = CityParam.MEMBER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @Parameter(hidden = true) @CookieValue(name = DeviceService.DEVICE_COOKIE_NAME, required = false) String deviceToken,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return valveService.getValve(principal.memberId(), deviceToken, cityId);
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Save a valve report: notes, and optionally the beer count and the cash count",
            description = "stockLines: the counted products, applied at once like a stocktake. cashCountedCents: what "
                    + "is in the cash box; the difference is recorded as a correction. At least one of note, "
                    + "stockLines and cashCountedCents. All or nothing. Answers with the valve page. Needs the "
                    + "X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Saved; the valve page"),
            @ApiResponse(responseCode = "400", description = "Invalid or empty report (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to keep watch (161), a product counted "
                    + "twice (125), city not active (164), CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown product or another city's, or no such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValvePageDto createReport(
            @Parameter(description = CityParam.MEMBER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestBody @Valid ValveReportCreateRequestDto request,
            @Parameter(hidden = true) @CookieValue(name = DeviceService.DEVICE_COOKIE_NAME, required = false) String deviceToken,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        valveService.createReport(principal.memberId(), deviceToken, cityId, request);
        return valveService.getValve(principal.memberId(), deviceToken, cityId);
    }

    @GetMapping("/reports")
    @Operation(summary = "Past valve reports of the city, newest first",
            description = ValveService.PAGE_SIZE + " per page. For whoever may keep watch there; also with a PIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Invalid page (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to keep watch (161), city not active (164)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValveReportPageDto getReports(
            @Parameter(description = CityParam.MEMBER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page,
            @Parameter(hidden = true) @CookieValue(name = DeviceService.DEVICE_COOKIE_NAME, required = false) String deviceToken,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return valveService.getWatchReports(principal.memberId(), deviceToken, cityId, page);
    }

    @GetMapping("/reports/{reportId}")
    @Operation(summary = "One past valve report with its beer count, product by product",
            description = "As it was that day: later sales and renamed products do not change it. lines is empty when the "
                    + "beer was not counted. For whoever may keep watch in the city; also with a PIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to keep watch (161), city not active (164)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such report in the city, or no such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValveReportDetailDto getReport(
            @Parameter(description = CityParam.MEMBER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @PathVariable Long reportId,
            @Parameter(hidden = true) @CookieValue(name = DeviceService.DEVICE_COOKIE_NAME, required = false) String deviceToken,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return valveService.getWatchReport(principal.memberId(), deviceToken, cityId, reportId);
    }

    @PostMapping("/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Start keeping watch: a PIN session lasts 30 minutes instead of 1",
            description = "Call when the valve page opens. A password session already lasts 30 minutes. Needs the "
                    + "X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Session lengthened"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to keep watch (161), city not active (164), "
                    + "CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void startWatch(
            @Parameter(description = CityParam.MEMBER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @Parameter(hidden = true) @CookieValue(name = DeviceService.DEVICE_COOKIE_NAME, required = false) String deviceToken,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal,
            HttpServletRequest request) {
        valveService.startWatch(principal, deviceToken, cityId, request);
    }

    @DeleteMapping("/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Stop keeping watch: a PIN session is back to 1 minute",
            description = "Call when leaving the valve page. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Back to the normal session length"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void endWatch(@Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal,
                         HttpServletRequest request) {
        valveService.endWatch(principal, request);
    }
}
