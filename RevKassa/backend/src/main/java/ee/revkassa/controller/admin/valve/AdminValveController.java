package ee.revkassa.controller.admin.valve;

import ee.revkassa.controller.admin.valve.dto.ValveLevelDto;
import ee.revkassa.controller.admin.valve.dto.ValveLevelsUpdateRequestDto;
import ee.revkassa.controller.admin.valve.dto.ValveReportPageDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/valve")
@RequiredArgsConstructor
public class AdminValveController {

    private static final int MAX_PAGE = 10_000;

    private final ValveService valveService;

    @GetMapping("/levels")
    @Operation(summary = "Every membership level and whether its members may keep watch",
            description = "Admins may always. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<ValveLevelDto> getLevels() {
        return valveService.getLevels();
    }

    @PutMapping("/levels")
    @Operation(summary = "Choose the levels whose members may keep watch",
            description = "Replaces the whole list; empty = admins only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Saved; every level with the new choice"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown level (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<ValveLevelDto> saveLevels(@RequestBody @Valid ValveLevelsUpdateRequestDto request,
                                          @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return valveService.saveLevels(request, principal.memberId());
    }

    @GetMapping("/reports")
    @Operation(summary = "Valve reports, newest first",
            description = ValveService.ADMIN_PAGE_SIZE + " per page. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Invalid page (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ValveReportPageDto getReports(@RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return valveService.getReports(page);
    }
}
