package ee.revkassa.service;

import ee.revkassa.controller.admin.product.dto.AdminProductDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.DataNotFoundException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.image.ImageResizer;
import ee.revkassa.infrastructure.image.ImageResizer.ResizedImage;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.product.ProductMapper;
import ee.revkassa.persistence.product.ProductRepository;
import ee.revkassa.persistence.productimage.ProductImage;
import ee.revkassa.persistence.productimage.ProductImageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Product pictures for the buy view. The server keeps only its own shrunk copy, never the uploaded file. Changing
 * the picture does not change the product's version, so an open product form can still be saved.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductImageService {

    // Twice the tile's picture size, so it stays sharp on the tablet's screen
    public static final int MAX_SIDE = 240;

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductMapper productMapper;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional
    public AdminProductDto saveImage(Long productId, byte[] upload, Long adminId) {
        validateProductExists(productId);
        if (upload == null || upload.length == 0) {
            throw new BadRequestException(Error.IMAGE_INVALID);
        }
        ResizedImage resized = ImageResizer.resize(upload, MAX_SIDE);
        // Locks the product row first, so two uploads at once are saved one after the other
        productRepository.nextImageVersion(productId);
        ProductImage image = productImageRepository.findById(productId).orElseGet(ProductImage::new);
        image.setProductId(productId);
        image.setContentType(resized.contentType());
        image.setImageData(resized.data());
        image.setUpdatedAt(OffsetDateTime.now(clock));
        productImageRepository.save(image);
        recordInAuditLog(AuditActionEnum.PRODUCT_IMAGE_SAVED, productId, adminId);
        log.info("Product image saved: productId={}, contentType={}, bytes={}, adminId={}",
                productId, resized.contentType(), resized.data().length, adminId);
        return productMapper.toAdminProductDto(getValidProductBy(productId));
    }

    @Transactional
    public void deleteImage(Long productId, Long adminId) {
        validateProductExists(productId);
        productRepository.removeImageVersion(productId);
        productImageRepository.findById(productId).ifPresent(productImageRepository::delete);
        recordInAuditLog(AuditActionEnum.PRODUCT_IMAGE_DELETED, productId, adminId);
        log.info("Product image removed: productId={}, adminId={}", productId, adminId);
    }

    private void recordInAuditLog(AuditActionEnum action, Long productId, Long adminId) {
        Product product = getValidProductBy(productId);
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.PRODUCT, product.getId(), product.getName()));
    }

    @Transactional(readOnly = true)
    public ProductImage getImage(Long productId) {
        return productImageRepository.findById(productId)
                .orElseThrow(() -> new DataNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private void validateProductExists(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND);
        }
    }

    private Product getValidProductBy(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }
}
