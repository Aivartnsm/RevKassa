package ee.revkassa.controller.admin.cash;

import ee.revkassa.controller.admin.cash.dto.CashMovementRequestDto;
import ee.revkassa.controller.admin.cash.dto.CashPageDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.CashService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiresPermission(AdminPageEnum.CASH)
@RequestMapping("/api/admin/cash")
@RequiredArgsConstructor
public class AdminCashController {

    private static final int MAX_PAGE = 10_000;

    private final CashService cashService;

    @GetMapping
    @Operation(summary = "The city's cash box: how much should be in it and its movements, newest first",
            description = "Cash purchases, their reversals, withdrawals, deposits and counts. "
                    + CashService.PAGE_SIZE + " per page. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Invalid page (errorCode 103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public CashPageDto getCash(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return cashService.getCash(cityId, page);
    }

    @PostMapping("/movements")
    @Operation(summary = "Take money to the bank, put money in, or record a count of the city's box",
            description = "WITHDRAWAL / DEPOSIT: amountCents > 0 is the amount moved. COUNT: amountCents is what was "
                    + "counted; the difference to the expected balance is recorded as a correction. A note is "
                    + "required. Answers with the first page. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Recorded; the box with the new balance"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103), or a withdrawal larger than the balance (160)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public CashPageDto addMovement(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestBody @Valid CashMovementRequestDto request,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return cashService.addMovement(cityId, request, principal.memberId());
    }
}
