package ee.revkassa.controller.me;

import ee.revkassa.controller.me.dto.MemberCityClaimsDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.service.MemberClaimService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/me/claims")
@RequiredArgsConstructor
public class MemberClaimController {

    private final MemberClaimService memberClaimService;

    @GetMapping
    @Operation(summary = "What you owe, city by city: open claims, the unpaid bar by month and your newest receipts",
            description = "Any logged-in member (PIN or password), only their own. One item per city the member has rows in, "
                    + "an empty list when there are none. Settled claims are in GET /api/me/entries.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Member deactivated (112)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<MemberCityClaimsDto> getMyClaims(@Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return memberClaimService.getMemberClaims(principal.memberId());
    }
}
