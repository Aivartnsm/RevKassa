package ee.revkassa.controller.admin.receipt;

import ee.revkassa.controller.admin.receipt.dto.ReceiptSourceDto;
import ee.revkassa.controller.admin.receipt.dto.ReceiptSourceRequestDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.CityScopeEnum;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.ReceiptSourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiresPermission(value = AdminPageEnum.RECEIPTS, city = CityScopeEnum.SHARED)
@RequestMapping("/api/admin/receipt-sources")
@RequiredArgsConstructor
public class AdminReceiptSourceController {

    private final ReceiptSourceService receiptSourceService;

    @GetMapping
    @Operation(summary = "Every receipt source by name, also those switched off",
            description = "Shared by all cities. reportGroup is where the monthly report counts it.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<ReceiptSourceDto> getSources() {
        return receiptSourceService.getSources();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a receipt source",
            description = "For every city. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Added"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103) or the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "The name is taken (171), not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ReceiptSourceDto createSource(@RequestBody @Valid ReceiptSourceRequestDto receiptSourceRequest,
                                         @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return receiptSourceService.createSource(receiptSourceRequest, principal.memberId());
    }

    @PutMapping("/{sourceId}")
    @Operation(summary = "Change a receipt source",
            description = "A source that receipts already use keeps its name; switch it off and add a new one instead. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103) or the body cannot be read (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "The name is taken (171) or the source is in use and cannot be renamed (172), not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such source (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ReceiptSourceDto updateSource(@PathVariable Long sourceId, @RequestBody @Valid ReceiptSourceRequestDto receiptSourceRequest,
                                         @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return receiptSourceService.updateSource(sourceId, receiptSourceRequest, principal.memberId());
    }
}
