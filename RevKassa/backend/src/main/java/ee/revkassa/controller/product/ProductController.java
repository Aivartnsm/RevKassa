package ee.revkassa.controller.product;

import ee.revkassa.controller.common.CityParam;
import ee.revkassa.controller.product.dto.ProductDto;
import ee.revkassa.infrastructure.error.ApiError;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.infrastructure.security.MemberPrincipal;
import ee.revkassa.persistence.productimage.ProductImage;
import ee.revkassa.service.ProductImageService;
import ee.revkassa.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final ProductImageService productImageService;

    @GetMapping
    @Operation(summary = "The city's active products for the purchase view, in sort order, with price and stock",
            description = "Any logged-in member (PIN or password session). Hidden products are left out.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OK"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Member was deactivated, session ended (112), city not active (164)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such city (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<ProductDto> findActiveProducts(
            @Parameter(description = CityParam.MEMBER_DESCRIPTION) @RequestParam(required = false) Long cityId,
            @Parameter(hidden = true) @CookieValue(name = DeviceService.DEVICE_COOKIE_NAME, required = false) String deviceToken,
            @Parameter(hidden = true) @AuthenticationPrincipal MemberPrincipal principal) {
        return productService.findActiveProducts(principal.memberId(), deviceToken, cityId);
    }

    @GetMapping("/{productId}/image")
    @Operation(summary = "The product's picture (JPEG or PNG, at most 480x480)",
            description = "Any logged-in member. The UI adds ?v=imageVersion to the URL, so the picture is cached "
                    + "privately for 30 days and a new picture gets a new URL.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The picture"),
            @ApiResponse(responseCode = "304", description = "Not changed since the browser's copy (ETag)"),
            @ApiResponse(responseCode = "401", description = "Session missing or expired (errorCode 115)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "The product has no picture (101)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<byte[]> getProductImage(@PathVariable Long productId) {
        ProductImage image = productImageService.getImage(productId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                .eTag(String.valueOf(image.getUpdatedAt().toInstant().toEpochMilli()))
                .body(image.getImageData());
    }
}
