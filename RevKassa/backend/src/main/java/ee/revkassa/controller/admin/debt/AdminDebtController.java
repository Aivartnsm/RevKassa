package ee.revkassa.controller.admin.debt;

import ee.revkassa.controller.admin.debt.dto.DebtCommentUpdateRequestDto;
import ee.revkassa.controller.admin.debt.dto.DebtDetailDto;
import ee.revkassa.controller.admin.debt.dto.DebtDto;
import ee.revkassa.controller.admin.debt.dto.DebtOverviewDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.CityScopeEnum;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.DebtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiresPermission(value = AdminPageEnum.DEBTS, city = CityScopeEnum.ALL_UNLESS_GIVEN)
@RequestMapping("/api/admin/debts")
@RequiredArgsConstructor
public class AdminDebtController {

    private final DebtService debtService;

    @GetMapping
    @Operation(summary = "Who owes and how much, with totals and the cities' IBANs",
            description = "Lists every member of the active unit, and others whose balance is not 0 or who have an open claim. Resigned and "
                    + "deceased members are only in formerDebtorCount and formerDebtCents. With cityId: members whose home city it is or who "
                    + "have claims, receipts or bar purchases there. Without it a member's cities are added up. owedCents: positive = debt.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "cityId is not a number (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118) or no right to the debts page in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DebtOverviewDto getDebts(@Parameter(description = CityParam.FILTER_DESCRIPTION) @RequestParam(required = false) Long cityId) {
        return debtService.getDebts(cityId);
    }

    @GetMapping("/{memberId}")
    @Operation(summary = "One member's open claims and balance",
            description = "Unpaid bar purchases are added up by month in barMonths; they have no due date. Also for a member who is not in the list, "
                    + "if they belong to the city or have rows there.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "An id is not a number (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118) or no right to the debts page in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city, or no such member in it (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DebtDetailDto getMemberDebt(@PathVariable Long memberId,
                                       @Parameter(description = CityParam.FILTER_DESCRIPTION) @RequestParam(required = false) Long cityId) {
        return debtService.getMemberDebt(memberId, cityId);
    }

    @PutMapping("/{memberId}/comment")
    @Operation(summary = "Change the treasurer's comment and agreement",
            description = "Both at once; they are the member's, the same in every city. Send the version from the list or the detail. "
                    + "Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "400", description = "Text over 1000 characters or version missing (103), the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118), no right to change debts in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city, or no such member in it (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "The member was changed by someone else meanwhile, load again (105)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DebtDto updateComment(@PathVariable Long memberId,
                                 @Parameter(description = CityParam.FILTER_DESCRIPTION) @RequestParam(required = false) Long cityId,
                                 @RequestBody @Valid DebtCommentUpdateRequestDto debtCommentUpdateRequest,
                                 @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return debtService.updateComment(memberId, cityId, debtCommentUpdateRequest, principal.memberId());
    }
}
