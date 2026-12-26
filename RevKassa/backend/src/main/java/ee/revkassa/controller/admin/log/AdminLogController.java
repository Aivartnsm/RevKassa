package ee.revkassa.controller.admin.log;

import ee.revkassa.controller.admin.log.dto.AuditLogPageDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.CityScopeEnum;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.auditlog.AuditCategoryEnum;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequiresPermission(value = AdminPageEnum.LOGS, city = CityScopeEnum.ALL_UNLESS_GIVEN)
@RequestMapping("/api/admin/logs")
@RequiredArgsConstructor
public class AdminLogController {

    private static final int MAX_PAGE = 10_000;

    private final AuditLogService auditLogService;

    @GetMapping
    @Operation(summary = "The activity log: who did what with what, newest first",
            description = "Every change, login (also failed ones) and logout since the log was installed. "
                    + AuditLogService.PAGE_SIZE + " per page. Optional filters: from and to as YYYY-MM-DD (both "
                    + "days included, club time), cityId (only what was done in that city: logins and shared data have "
                    + "none), actorId, category, search (part of a name or the details, any "
                    + "case). Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "from after to (errorCode 142), invalid page, "
                    + "category or search (103), malformed date (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public AuditLogPageDto getLogs(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = CityParam.FILTER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) AuditCategoryEnum category,
            @RequestParam(required = false) @Size(max = 100) String search,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return auditLogService.getLogs(from, to, cityId, actorId, category, search, page);
    }
}
