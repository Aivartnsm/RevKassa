package ee.revkassa.controller.admin.imagelibrary;

import ee.revkassa.controller.admin.imagelibrary.dto.LibraryImageDto;
import ee.revkassa.controller.admin.imagelibrary.dto.LibraryImagePageDto;
import ee.revkassa.controller.admin.imagelibrary.dto.LibraryImageUpdateRequestDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.CityScopeEnum;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.libraryimage.LibraryImage;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.ImageLibraryService;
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
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;

@RestController
@RequiresPermission(value = AdminPageEnum.IMAGE_LIBRARY, city = CityScopeEnum.SHARED)
@RequestMapping("/api/admin/image-library")
@RequiredArgsConstructor
public class AdminImageLibraryController {

    private static final int MAX_PAGE = 10_000;
    // A library picture never changes after upload: the browser may keep it as long as it likes
    private static final CacheControl CACHE_FOR_A_YEAR = CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable();

    private final ImageLibraryService imageLibraryService;

    // The product page chooses a picture from the library
    @GetMapping
    @RequiresPermission(value = {AdminPageEnum.IMAGE_LIBRARY, AdminPageEnum.PRODUCTS}, city = CityScopeEnum.SHARED)
    @Operation(summary = "Pictures in the image library by name, " + ImageLibraryService.PAGE_SIZE + " per page",
            description = "search: words of the name in order, any case, accents and punctuation ignored (\"joulu\" finds "
                    + "\"Jõuluporter\", \"coq porter\" finds \"A. Le Coq Porter\"). Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "400", description = "Invalid page or search (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public LibraryImagePageDto getImages(@RequestParam(required = false) @Size(max = 100) String search,
                                         @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return imageLibraryService.getImages(search, page);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add one picture to the library",
            description = "Multipart part 'file': JPEG, PNG or WebP up to 5 MB; optional part 'name', else the name "
                    + "comes from the file name (\"double-bock.png\" → \"Double Bock\"). A transparent picture loses "
                    + "its empty edges and is shrunk to fit 480x480, like a product's picture. Needs the X-XSRF-TOKEN "
                    + "header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Added"),
            @ApiResponse(responseCode = "400", description = "Not a usable picture or too big (159), file part missing (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public LibraryImageDto addImage(@RequestPart("file") MultipartFile file,
                                    @RequestPart(value = "name", required = false) String name,
                                    @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) throws IOException {
        return imageLibraryService.addImage(file.getBytes(), file.getOriginalFilename(), name, principal.memberId());
    }

    @PutMapping("/{imageId}")
    @Operation(summary = "Rename a library picture",
            description = "Products that already use the picture keep their copy. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Renamed"),
            @ApiResponse(responseCode = "400", description = "Invalid name (103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such picture (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public LibraryImageDto renameImage(@PathVariable Long imageId, @RequestBody @Valid LibraryImageUpdateRequestDto request,
                                       @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return imageLibraryService.renameImage(imageId, request.getName(), principal.memberId());
    }

    @DeleteMapping("/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a library picture",
            description = "Products that already use the picture keep their copy. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such picture (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void deleteImage(@PathVariable Long imageId,
                            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        imageLibraryService.deleteImage(imageId, principal.memberId());
    }

    @GetMapping("/{imageId}/image")
    @RequiresPermission(value = {AdminPageEnum.IMAGE_LIBRARY, AdminPageEnum.PRODUCTS}, city = CityScopeEnum.SHARED)
    @Operation(summary = "A library picture (at most 480x480)", description = "Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The picture"),
            @ApiResponse(responseCode = "404", description = "No such picture (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<byte[]> getImage(@PathVariable Long imageId) {
        LibraryImage image = imageLibraryService.getImage(imageId);
        return picture(image, image.getImageData());
    }

    @GetMapping("/{imageId}/thumbnail")
    @RequiresPermission(value = {AdminPageEnum.IMAGE_LIBRARY, AdminPageEnum.PRODUCTS}, city = CityScopeEnum.SHARED)
    @Operation(summary = "A library picture's thumbnail (at most 160x160), for the list",
            description = "Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The thumbnail"),
            @ApiResponse(responseCode = "404", description = "No such picture (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<byte[]> getThumbnail(@PathVariable Long imageId) {
        LibraryImage image = imageLibraryService.getImage(imageId);
        return picture(image, image.getThumbnailData());
    }

    private static ResponseEntity<byte[]> picture(LibraryImage image, byte[] data) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CACHE_FOR_A_YEAR)
                .eTag("library-" + image.getId())
                .body(data);
    }
}
