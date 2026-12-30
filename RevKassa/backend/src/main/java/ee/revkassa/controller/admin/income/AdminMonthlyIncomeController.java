package ee.revkassa.controller.admin.income;

import ee.revkassa.controller.admin.income.dto.MonthlyIncomeDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.CityScopeEnum;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.receiptsource.ReceiptGroupEnum;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.MonthlyIncomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequiresPermission(value = AdminPageEnum.MONTHLY_INCOME, city = CityScopeEnum.ALL_UNLESS_GIVEN)
@RequestMapping("/api/admin/monthly-income")
@RequiredArgsConstructor
public class AdminMonthlyIncomeController {

    private final MonthlyIncomeService monthlyIncomeService;

    @GetMapping
    @Operation(summary = "One month's settled claims and receipts, by name and source, and the last 20 months",
            description = "A claim counts whole in the month it was fully settled in, under the source of the member's last receipt in the city up to "
                    + "that day. month as YYYY-MM; left out: the newest one with something settled. months and recentMonths have only such months. "
                    + "Paid bar purchases are named Baar, one row for a member's purchases of one month settled on the same day; withoutBar = true "
                    + "calculates as if there were none, like the treasurer's sheet. barCashCents is apart from everything else.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK (zeros for a month without anything)"),
            @ApiResponse(responseCode = "400", description = "Invalid month, source, cityId or withoutBar (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118) or no right to the page in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public MonthlyIncomeDto getMonthlyIncome(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(required = false) ReceiptGroupEnum source,
            @Parameter(description = CityParam.FILTER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(defaultValue = "false") boolean withoutBar) {
        return monthlyIncomeService.getMonthlyIncome(month, source, cityId, !withoutBar);
    }
}
