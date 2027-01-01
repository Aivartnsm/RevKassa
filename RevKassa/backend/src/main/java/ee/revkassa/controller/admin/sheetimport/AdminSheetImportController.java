package ee.revkassa.controller.admin.sheetimport;

import ee.revkassa.controller.admin.sheetimport.dto.SheetImportDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetImportRequestDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetPreviewDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.AdminOnly;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.service.SheetImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

// It makes members and changes the balances of every city, so no role opens it
@RestController
@AdminOnly
@RequestMapping("/api/admin/import")
@RequiredArgsConstructor
public class AdminSheetImportController {

    private final SheetImportService sheetImportService;

    @GetMapping
    @Operation(summary = "Whether the treasurer's sheet has been imported", description = "When, by whom and how many rows. ADMIN only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK; imported = false while it is not done"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118), not ADMIN (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public SheetImportDto getImport() {
        return sheetImportService.getImport();
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "What importing the treasurer's sheet would do; saves nothing",
            description = "Multipart part 'file': the .xlsx, up to 5 MB; it is not kept. Shows who gets the rows and in which city, problems in "
                    + "the sheet, claims and receipts that are already in the app, and where the sheet's own results differ from the app's "
                    + "calculation without the bar. ADMIN only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Not the treasurer's sheet or too big (175), file part missing (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Already imported (178), an account outside the sheet has the register name of someone in "
                    + "it (169), not ADMIN (167), not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public SheetPreviewDto preview(@RequestPart("file") MultipartFile file) throws IOException {
        return sheetImportService.preview(file.getBytes());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Import the treasurer's sheet, once; all of it or nothing",
            description = "Multipart parts 'file' (the previewed .xlsx) and 'request' (JSON: fileHash from the preview, and members whose city or "
                    + "account the admin changed). Nobody gets an email or a PIN. Claims and receipts already in the app stay and come after the "
                    + "sheet's rows in the order. ADMIN only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Imported"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103); a choice for an unknown person or account, or one account for two "
                    + "people (104); not the treasurer's sheet (175); rows that cannot be read (176)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Already imported (178), city not active (164), register name already belongs to another "
                    + "account (169), not ADMIN (167), not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Not the file that was previewed (177)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public SheetImportDto importSheet(@RequestPart("file") MultipartFile file, @RequestPart("request") @Valid SheetImportRequestDto request,
                                      @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) throws IOException {
        return sheetImportService.importSheet(file.getBytes(), request, principal.memberId());
    }
}
