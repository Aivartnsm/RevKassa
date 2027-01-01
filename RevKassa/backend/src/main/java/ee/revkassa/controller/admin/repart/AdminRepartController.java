package ee.revkassa.controller.admin.repart;

import ee.revkassa.controller.admin.member.dto.AdjustmentCreateRequestDto;
import ee.revkassa.controller.admin.repart.dto.RepartCreateRequestDto;
import ee.revkassa.controller.admin.repart.dto.RepartCreateResponseDto;
import ee.revkassa.controller.admin.repart.dto.RepartDeleteResponseDto;
import ee.revkassa.controller.admin.repart.dto.RepartPreviewDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.RepartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequiresPermission(AdminPageEnum.CLAIMS)
@RequestMapping("/api/admin/reparts")
@RequiredArgsConstructor
public class AdminRepartController {

    // Shorter than a claim's (500), so that " (30 klubi)" fits after it
    private static final int MAX_DESCRIPTION_LENGTH = 480;

    private final RepartService repartService;

    @GetMapping("/preview")
    @Operation(summary = "How a shared cost would be divided between the members living in a city",
            description = "Members who live there, whatever their home city, and whose level takes part; without alumni, resigned, deceased and "
                    + "disciplined members and those exempt on the date (today if left out). The 30-klubi is on the list with 0. Half a cent "
                    + "is rounded up. Nothing is saved.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Amount, description or date missing, malformed or out of range (103, 104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118) or no right to the claims page in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public RepartPreviewDto getPreview(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                                       @RequestParam @Min(1) @Max(AdjustmentCreateRequestDto.MAX_AMOUNT_CENTS) long amountCents,
                                       @RequestParam @NotBlank @Size(max = MAX_DESCRIPTION_LENGTH) String description,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return repartService.getPreview(cityId, amountCents, description, date);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add the repart's rows as claims in the city, all or none",
            description = "Rows are added as sent and in that order, also those of 0; they are due 21 days after date. Any member may be on the "
                    + "list, also more than once. batchId is the preview's: a second request with it is refused. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Added"),
            @ApiResponse(responseCode = "400", description = "No rows or invalid fields (103), the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118), no right to change claims in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such member or city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "This repart has already been added (182)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public RepartCreateResponseDto addRepart(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                                             @RequestBody @Valid RepartCreateRequestDto repartCreateRequest,
                                             @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return repartService.addRepart(cityId, repartCreateRequest, principal.memberId());
    }

    @DeleteMapping("/{batchId}")
    @Operation(summary = "Take a whole repart back",
            description = "Deletes every claim of it that is not deleted yet, also changed ones. cityId is the repart's city; a claim moved to "
                    + "another city needs the right there too. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Deleted"),
            @ApiResponse(responseCode = "400", description = "Malformed batchId (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118), no right to change claims in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such repart, or all of it is deleted (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "A claim was changed by someone else at the same moment, try again (105)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public RepartDeleteResponseDto deleteRepart(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                                                @PathVariable UUID batchId,
                                                @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return repartService.deleteRepart(batchId, principal);
    }
}
