package ee.revkassa.controller.admin.membershipfee;

import ee.revkassa.controller.admin.membershipfee.dto.ChargeWaiveRequestDto;
import ee.revkassa.controller.admin.membershipfee.dto.MembershipChargeDto;
import ee.revkassa.controller.admin.membershipfee.dto.MonthChargesDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.MembershipChargeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequiresPermission(AdminPageEnum.FEES)
@RequestMapping("/api/admin/fees")
@RequiredArgsConstructor
public class AdminMembershipFeeController {

    private final MembershipChargeService membershipChargeService;

    @GetMapping("/charges")
    @Operation(summary = "The monthly fees the app charged by itself until B61: one month by member name, with charged and waived totals",
            description = "month as \"YYYY-MM\", the newest month with charges if left out; months lists all of them. Each fee keeps the level and amount it "
                    + "was charged with. Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK (empty list for a month nobody was charged for)"),
            @ApiResponse(responseCode = "400", description = "Malformed month (errorCode 104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public MonthChargesDto getMonthCharges(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return membershipChargeService.getMonthCharges(cityId, month);
    }

    @PostMapping("/charges/{chargeId}/waive")
    @Operation(summary = "Waive (cancel) a charged monthly fee: what is left of its claim goes back to the member",
            description = "The note is required and the member sees it in their history. Any month, also for an "
                    + "inactive member; usually that is the whole fee. Final: to undo, use a "
                    + "balance adjustment. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Waived"),
            @ApiResponse(responseCode = "400", description = "Note missing or longer than 500 (errorCode 103), "
                    + "malformed id (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Already waived (141), not an admin password session or "
                    + "CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such charge (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public MembershipChargeDto waiveCharge(@PathVariable Long chargeId,
                                           @RequestBody @Valid ChargeWaiveRequestDto chargeWaiveRequest,
                                           @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return membershipChargeService.waiveCharge(chargeId, chargeWaiveRequest, principal.memberId());
    }
}
