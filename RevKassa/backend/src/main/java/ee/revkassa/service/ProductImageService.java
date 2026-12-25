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
import ee.revkassa.persistence.libraryimage.LibraryImage;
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

    // A bottle is shown up to 240 px tall on the tablet: twice that keeps it sharp on its screen
    public static final int MAX_SIDE = 480;

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductMapper productMapper;
    private final AuditLogService auditLogService;
    private final ImageLibraryService imageLibraryService;
    private final Clock clock;

    @Transactional
    public AdminProductDto saveImage(Long productId, byte[] upload, Long adminId) {
        validateProductExists(productId);
        if (upload == null || upload.length == 0) {
            throw new BadRequestException(Error.IMAGE_INVALID);
        }
        ResizedImage resized = ImageResizer.resize(upload, MAX_SIDE);
        store(productId, resized.contentType(), resized.data());
        recordInAuditLog(AuditActionEnum.PRODUCT_IMAGE_SAVED, productId, adminId, null);
        log.info("Product image saved: productId={}, contentType={}, bytes={}, adminId={}",
                productId, resized.contentType(), resized.data().length, adminId);
        return productMapper.toAdminProductDto(getValidProductBy(productId));
    }

    /**
     * The product gets its own copy of the library picture (already prepared on upload), so the library can change
     * without touching it.
     */
    @Transactional
    public AdminProductDto copyFromLibrary(Long productId, Long libraryImageId, Long adminId) {
        validateProductExists(productId);
        LibraryImage libraryImage = imageLibraryService.getImage(libraryImageId);
        store(productId, libraryImage.getContentType(), libraryImage.getImageData());
        recordInAuditLog(AuditActionEnum.PRODUCT_IMAGE_SAVED, productId, adminId, "kogust: " + libraryImage.getName());
        log.info("Product image copied from the library: productId={}, libraryImageId={}, adminId={}",
                productId, libraryImageId, adminId);
        return productMapper.toAdminProductDto(getValidProductBy(productId));
    }

    @Transactional
    public void deleteImage(Long productId, Long adminId) {
        validateProductExists(productId);
        productRepository.removeImageVersion(productId);
        productImageRepository.findById(productId).ifPresent(productImageRepository::delete);
        recordInAuditLog(AuditActionEnum.PRODUCT_IMAGE_DELETED, productId, adminId, null);
        log.info("Product image removed: productId={}, adminId={}", productId, adminId);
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

    // Locks the product row first (new imageVersion), so two pictures saved at once are stored one after the other
    private void store(Long productId, String contentType, byte[] data) {
        productRepository.nextImageVersion(productId);
        ProductImage image = productImageRepository.findById(productId).orElseGet(ProductImage::new);
        image.setProductId(productId);
        image.setContentType(contentType);
        image.setImageData(data);
        image.setUpdatedAt(OffsetDateTime.now(clock));
        productImageRepository.save(image);
    }

    private void recordInAuditLog(AuditActionEnum action, Long productId, Long adminId, String details) {
        Product product = getValidProductBy(productId);
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.PRODUCT, product.getId(), product.getName())
                .details(details)
                .city(product.getCity()));
    }
}
