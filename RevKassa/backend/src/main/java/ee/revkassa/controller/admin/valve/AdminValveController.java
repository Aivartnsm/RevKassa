package ee.revkassa.controller.admin.valve;

import ee.revkassa.controller.admin.valve.dto.ValveLevelDto;
import ee.revkassa.controller.admin.valve.dto.ValveLevelsUpdateRequestDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.controller.common.dto.ValveReportDetailDto;
import ee.revkassa.controller.common.dto.ValveReportPageDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.ValveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiresPermission(AdminPageEnum.VALVE)
@RequestMapping("/api/admin/valve")
@RequiredArgsConstructor
public class AdminValveController {

    private static final int MAX_PAGE = 10_000;

    private final ValveService valveService;

    @GetMapping("/levels")
    @Operation(summary = "Every membership level and whether its members may keep watch in the city",
            description = "Admins may always. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<ValveLevelDto> getLevels(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId) {
        return valveService.getLevels(cityId);
    }

    @PutMapping("/levels")
    @Operation(summary = "Choose the levels whose members may keep watch in the city",
            description = "Replaces the city's whole list; empty = admins only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Saved; every level with the new choice"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown level or city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<ValveLevelDto> saveLevels(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestBody @Valid ValveLevelsUpdateRequestDto request,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return valveService.saveLevels(cityId, request, principal.memberId());
    }

    @GetMapping("/reports")
    @Operation(summary = "The city's valve reports, newest first",
            description = ValveService.PAGE_SIZE + " per page. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Invalid page (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValveReportPageDto getReports(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return valveService.getReports(cityId, page);
    }

    @GetMapping("/reports/{reportId}")
    @Operation(summary = "One valve report with its beer count, product by product",
            description = "As it was that day. lines is empty when the beer was not counted. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such report (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValveReportDetailDto getReport(@PathVariable Long reportId) {
        return valveService.getReport(reportId);
    }
}
