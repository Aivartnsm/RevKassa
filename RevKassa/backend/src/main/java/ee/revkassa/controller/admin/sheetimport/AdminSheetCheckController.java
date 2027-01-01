package ee.revkassa.controller.admin.sheetimport;

import ee.revkassa.controller.admin.sheetimport.dto.BarMonthDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckSummaryDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetImportDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetTakeOverRequestDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.AdminOnly;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.service.SheetCheckService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.YearMonth;
import java.util.List;

// The sheet used beside the app after the import. It may add and delete in every city, so no role opens it
@RestController
@AdminOnly
@RequestMapping("/api/admin/import")
@RequiredArgsConstructor
public class AdminSheetCheckController {

    private final SheetCheckService sheetCheckService;

    @GetMapping("/checks")
    @Operation(summary = "Earlier comparisons with the treasurer's sheet", description = "The newest 50, newest first: when, by whom and how many "
            + "differences. ADMIN only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118), not ADMIN (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<SheetCheckSummaryDto> getChecks() {
        return sheetCheckService.getChecks();
    }

    @PostMapping(path = "/checks", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Compare the app with a newer treasurer's sheet",
            description = "Multipart part 'file': the .xlsx, up to 5 MB; it is not kept and nothing else is changed, only the numbers of differences "
                    + "are saved. Rows are matched by member, amount, date and text (receipts also by source), equal rows by their count; a row with "
                    + "one of them different is 'changed'. Balances and months are without the bar and with all cities added up. The sheet's claims "
                    + "'Baar kk-aaaa' are compared with the bar purchases of that month. ADMIN only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Compared"),
            @ApiResponse(responseCode = "400", description = "Not the treasurer's sheet or too big (175), file part missing (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not imported yet (179), parallel use ended (180), not ADMIN (167), not an admin "
                    + "password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public SheetCheckDto check(@RequestPart("file") MultipartFile file,
                               @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) throws IOException {
        return sheetCheckService.check(file.getBytes(), principal.memberId());
    }

    @PostMapping(path = "/take-over", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Make the chosen rows as they are in the sheet; all of them or none",
            description = "Multipart parts 'file' (the compared .xlsx) and 'request' (JSON: fileHash and the chosen differences; row alone = add, id "
                    + "alone = delete, both = change). Rows that both have also get the sheet's order. Every row is in the activity log. Answers "
                    + "with a new comparison of the same file. ADMIN only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Taken over"),
            @ApiResponse(responseCode = "400", description = "Invalid fields (103); the same row twice or a member the app does not have (104); not the "
                    + "treasurer's sheet (175); the sheet has rows that cannot be read (176)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not imported yet (179), parallel use ended (180), city not active (164), not ADMIN (167), "
                    + "not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Not the file that was compared (177), a row has changed since (181)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public SheetCheckDto takeOver(@RequestPart("file") MultipartFile file, @RequestPart("request") @Valid SheetTakeOverRequestDto request,
                                  @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) throws IOException {
        return sheetCheckService.takeOver(file.getBytes(), request, principal.memberId());
    }

    @PostMapping("/end-parallel-use")
    @Operation(summary = "Stop using the sheet beside the app", description = "Cannot be undone: nothing can be compared or taken over after it. "
            + "ADMIN only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Ended"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not imported yet (179), already ended (180), not ADMIN (167), not an admin password "
                    + "session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public SheetImportDto endParallelUse(@Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return sheetCheckService.endParallelUse(principal.memberId());
    }

    @GetMapping("/bar-months")
    @Operation(summary = "What each member bought at the bar in a month", description = "On their balance, all cities together, by register name: to "
            + "copy into the sheet as claims 'Baar kk-aaaa'. ADMIN only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "month missing or not yyyy-MM (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118), not ADMIN (167)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<BarMonthDto> getBarMonths(@RequestParam YearMonth month) {
        return sheetCheckService.getBarMonths(month);
    }
}
