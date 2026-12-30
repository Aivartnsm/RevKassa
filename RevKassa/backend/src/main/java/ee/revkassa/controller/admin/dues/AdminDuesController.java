package ee.revkassa.controller.admin.dues;

import ee.revkassa.controller.admin.dues.dto.DuesCreateRequestDto;
import ee.revkassa.controller.admin.dues.dto.DuesCreateResponseDto;
import ee.revkassa.controller.admin.dues.dto.DuesListDto;
import ee.revkassa.controller.admin.dues.dto.DuesSettingsDto;
import ee.revkassa.controller.admin.dues.dto.DuesSettingsUpdateRequestDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.DuesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequiresPermission(AdminPageEnum.FEES)
@RequestMapping("/api/admin/dues")
@RequiredArgsConstructor
public class AdminDuesController {

    private final DuesService duesService;

    @GetMapping
    @Operation(summary = "The list of membership fees for one city's members on a date",
            description = "Members whose home city it is and whose level pays the fee, without resigned and deceased ones. date as YYYY-MM-DD, "
                    + "the first day of this month if left out. A row of 0 has a reason and cannot be added. alreadyAdded: the member "
                    + "has a membership fee in that month, in any city. Nothing is saved.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Malformed date (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118) or no right to the fees page in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DuesListDto getDues(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return duesService.getDues(cityId, date);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add the confirmed membership fees as claims, all or none",
            description = "Send the rows of the list that are to be added, with the amounts it showed. The claims are due 21 days after date. "
                    + "When the city already has fees in the month (alreadyAddedCount > 0), repeatConfirmed = true is needed. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Added"),
            @ApiResponse(responseCode = "400", description = "No rows, a member twice or a date outside 1990-2100 (103), the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118), no right to change fees in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "The list has changed, load it again (173); the city already has fees in the month and repeatConfirmed is false (174)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DuesCreateResponseDto addDues(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                                         @RequestBody @Valid DuesCreateRequestDto duesCreateRequest,
                                         @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return duesService.addDues(cityId, duesCreateRequest, principal.memberId());
    }

    @GetMapping("/settings")
    @Operation(summary = "The city's two membership fee amounts")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118) or no right to the fees page in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DuesSettingsDto getSettings(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId) {
        return duesService.getSettings(cityId);
    }

    @PutMapping("/settings")
    @Operation(summary = "Change the city's membership fee amounts",
            description = "For fees added from now on. The version is the one of the city's payment details too. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "400", description = "Amount not above 0 or over 10 000 € (103), the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118), no right to change fees in the city (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Changed by someone else meanwhile, load it again (105)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public DuesSettingsDto updateSettings(@Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
                                          @RequestBody @Valid DuesSettingsUpdateRequestDto duesSettingsUpdateRequest,
                                          @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return duesService.updateSettings(cityId, duesSettingsUpdateRequest, principal.memberId());
    }
}
