package ee.revkassa.controller.admin.claim;

import ee.revkassa.controller.admin.claim.dto.ClaimDto;
import ee.revkassa.controller.admin.claim.dto.ClaimPageDto;
import ee.revkassa.controller.admin.claim.dto.ClaimUpdateRequestDto;
import ee.revkassa.controller.admin.claim.dto.ClaimsCreateRequestDto;
import ee.revkassa.controller.admin.claim.dto.ClaimsCreateResponseDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.CityScopeEnum;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.claim.ClaimSortEnum;
import ee.revkassa.persistence.claim.ClaimStatusEnum;
import ee.revkassa.persistence.claim.ClaimViewEnum;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.ClaimService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequiresPermission(value = AdminPageEnum.CLAIMS, city = CityScopeEnum.ALL_UNLESS_GIVEN)
@RequestMapping("/api/admin/claims")
@RequiredArgsConstructor
public class AdminClaimController {

    private static final int MAX_PAGE = 10_000;

    private final ClaimService claimService;

    @GetMapping
    @Operation(summary = "The treasurer's claims, 50 per page",
            description = "view: ALL, OPEN (something is left, without resigned members) or SETTLED. Optional filters: cityId, memberId, month of the "
                    + "claim date as YYYY-MM, status, source (whole, any case), search (part of a name or text, any case). Without sort the "
                    + "newest come first, in SETTLED by description. Bar purchases count in what is left but are not listed.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK (empty past the last page)"),
            @ApiResponse(responseCode = "400", description = "Invalid view, month, status, sort or page (103, 104)",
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
    public ClaimPageDto getClaims(
            @RequestParam(defaultValue = "ALL") ClaimViewEnum view,
            @Parameter(description = CityParam.FILTER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(required = false) ClaimStatusEnum status,
            @RequestParam(required = false) @Size(max = 100) String source,
            @RequestParam(required = false) @Size(max = 100) String search,
            @RequestParam(required = false) ClaimSortEnum sort,
            @RequestParam(defaultValue = "false") boolean descending,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return claimService.getClaims(view, cityId, memberId, month, status, source, search, sort, descending, page);
    }

    @PostMapping
    @RequiresPermission(AdminPageEnum.CLAIMS)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add one or more claims in one city, all or none",
            description = "They go last in the order, also with an earlier date, and change the balances at once. 1-200 at a time. "
                    + "A claim without dueDate is due 21 days after claimDate. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Added"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103) or the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such member or city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ClaimsCreateResponseDto addClaims(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                                              @RequestBody @Valid ClaimsCreateRequestDto claimsCreateRequest,
                                              @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return claimService.addClaims(cityId, claimsCreateRequest, principal.memberId());
    }

    @PutMapping("/{claimId}")
    @Operation(summary = "Change a claim: every field at once",
            description = "The claim keeps its place in the order; the balance changes by the difference. Another member or city moves it, "
                    + "which needs the right in both cities. Send the version it was read with. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103) or the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such claim, or it is deleted; no such member or city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Changed by someone else meanwhile, load it again (105)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ClaimDto updateClaim(@PathVariable Long claimId, @RequestBody @Valid ClaimUpdateRequestDto claimUpdateRequest,
                                @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return claimService.updateClaim(claimId, claimUpdateRequest, principal);
    }

    @DeleteMapping("/{claimId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a claim",
            description = "Its amount goes off the balance, and what is left of the member's other rows changes with it. The row stays for the "
                    + "history but is not shown any more. Send the version it was read with. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "400", description = "version missing (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such claim, or it is already deleted (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Changed by someone else meanwhile, load it again (105)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void deleteClaim(@PathVariable Long claimId, @RequestParam Long version,
                            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        claimService.deleteClaim(claimId, version, principal.memberId());
    }
}
