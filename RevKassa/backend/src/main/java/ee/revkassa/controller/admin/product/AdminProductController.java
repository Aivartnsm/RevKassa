package ee.revkassa.controller.admin.product;

import ee.revkassa.controller.admin.product.dto.AdminProductDto;
import ee.revkassa.controller.admin.product.dto.ProductCreateRequestDto;
import ee.revkassa.controller.admin.product.dto.ProductUpdateRequestDto;
import ee.revkassa.controller.common.CityParam;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.infrastructure.security.RequiresPermission;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.service.ProductImageService;
import ee.revkassa.service.ProductService;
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
import java.util.List;

@RestController
@RequiresPermission(AdminPageEnum.PRODUCTS)
@RequestMapping("/api/admin/products")
@RequiredArgsConstructor
public class AdminProductController {

    private final ProductService productService;
    private final ProductImageService productImageService;

    // Deliveries and stocktakes list the products too
    @GetMapping
    @RequiresPermission({AdminPageEnum.PRODUCTS, AdminPageEnum.DELIVERY, AdminPageEnum.STOCKTAKE})
    @Operation(summary = "The city's products including hidden ones, in sort order",
            description = "Admin password session only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<AdminProductDto> findAllProducts(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId) {
        return productService.findAllProducts(cityId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a product to the city (stock starts at 0, deliveries add to it)",
            description = "Price in cents, must be > 0. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Invalid fields, e.g. name missing or price not > 0 (errorCode 103)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public AdminProductDto createProduct(
            @Parameter(description = CityParam.DESCRIPTION) @RequestParam(required = false) Long cityId,
            @RequestBody @Valid ProductCreateRequestDto productCreateRequest,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return productService.createProduct(cityId, productCreateRequest, principal.memberId());
    }

    @PutMapping("/{productId}")
    @Operation(summary = "Change a product: name, style, volume, price, low stock limit, order, shown/hidden",
            description = "Send back the version you loaded; if someone saved in between, 409 and nothing changes. "
                    + "A new price applies to new purchases only. Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Updated, with the new version"),
            @ApiResponse(responseCode = "400", description = "Invalid fields or malformed id (errorCode 103 / 104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such product (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Someone else changed the product meanwhile; reload (105)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public AdminProductDto updateProduct(@PathVariable Long productId,
                                         @RequestBody @Valid ProductUpdateRequestDto productUpdateRequest,
                                         @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return productService.updateProduct(productId, productUpdateRequest, principal.memberId());
    }

    @PutMapping(value = "/{productId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Set or replace the product's picture for the buy view",
            description = "Multipart part 'file': JPEG, PNG or WebP up to 5 MB. A transparent picture loses its empty edges, then the server "
                    + "shrinks it to fit 480x480 and keeps only that. Does not change the product's version. "
                    + "Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Saved; the product with its new imageVersion"),
            @ApiResponse(responseCode = "400", description = "Not a usable picture or too big (errorCode 159), file part missing (104)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such product (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public AdminProductDto saveProductImage(@PathVariable Long productId, @RequestPart("file") MultipartFile file,
                                            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) throws IOException {
        return productImageService.saveImage(productId, file.getBytes(), principal.memberId());
    }

    @PutMapping("/{productId}/image/from-library/{libraryImageId}")
    @Operation(summary = "Give the product a picture from the image library",
            description = "Copies the library picture to the product, so later changes in the library do not touch "
                    + "it. Raises imageVersion like an upload; does not change the product's version. Needs the "
                    + "X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Saved; the product with its new imageVersion"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such product or library picture (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public AdminProductDto copyImageFromLibrary(@PathVariable Long productId, @PathVariable Long libraryImageId,
                                                @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return productImageService.copyFromLibrary(productId, libraryImageId, principal.memberId());
    }

    @DeleteMapping("/{productId}/image")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove the product's picture", description = "Needs the X-XSRF-TOKEN header.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Removed (also when there was none)"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Not an admin password session or CSRF token missing (118)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such product (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void deleteProductImage(@PathVariable Long productId,
                                   @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        productImageService.deleteImage(productId, principal.memberId());
    }
}
