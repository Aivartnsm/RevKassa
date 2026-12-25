package ee.revkassa.service;

import ee.revkassa.controller.admin.product.dto.AdminProductDto;
import ee.revkassa.controller.admin.product.dto.ProductCreateRequestDto;
import ee.revkassa.controller.admin.product.dto.ProductUpdateRequestDto;
import ee.revkassa.controller.product.dto.ProductDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.persistence.product.ProductShapeEnum;
import ee.revkassa.persistence.product.ProductMapper;
import ee.revkassa.persistence.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Products and their current prices, each city its own. Products are never deleted (purchases refer to them): an
 * admin hides one with active = false. Stock is not edited here; it follows the stock ledger.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private static final int BOTTLE_FROM_ML = 500;

    private final ProductRepository productRepository;
    private final ProductMapper productMapper;
    private final MemberRepository memberRepository;
    private final CityResolver cityResolver;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ProductDto> findActiveProducts(Long memberId, String deviceToken, Long cityId) {
        City city = cityResolver.getMemberCity(getValidMemberBy(memberId), deviceToken, cityId);
        return productMapper.toProductDtos(productRepository.findActiveProducts(city.getId()));
    }

    @Transactional(readOnly = true)
    public List<AdminProductDto> findAllProducts(Long cityId) {
        City city = cityResolver.getAdminCity(cityId);
        return productMapper.toAdminProductDtos(productRepository.findAllProducts(city.getId()));
    }

    @Transactional
    public AdminProductDto createProduct(Long cityId, ProductCreateRequestDto request, Long adminId) {
        City city = cityResolver.getAdminCity(cityId);
        Product product = productMapper.toProduct(request);
        product.setCity(city);
        normalizeTexts(product);
        product.setShape(request.getShape() != null ? request.getShape() : shapeForVolume(request.getVolumeMl()));
        product.setLabelColor(normalizeColor(request.getLabelColor()));
        product.setStockQty(0);
        OffsetDateTime now = OffsetDateTime.now(clock);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productRepository.save(product);
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.PRODUCT_CREATED).target(AuditTargetTypeEnum.PRODUCT,
                product.getId(), product.getName()).details(new AuditDetails()
                .addEuro("hind", product.getPriceCents())
                .addEuro("ostuhind", product.getCostCents())
                .add("kuju", shapeText(product.getShape()))
                .add("etiketi värv", product.getLabelColor())).city(city));
        log.info("Product created: productId={}, cityId={}, priceCents={}, adminId={}",
                product.getId(), city.getId(), product.getPriceCents(), adminId);
        return productMapper.toAdminProductDto(product);
    }

    @Transactional
    public AdminProductDto updateProduct(Long productId, ProductUpdateRequestDto request, Long adminId) {
        Product product = getValidProductBy(productId);
        validateVersion(product, request.getVersion());
        Long oldPriceCents = product.getPriceCents();
        ProductState before = ProductState.of(product);
        productMapper.updateProduct(request, product);
        normalizeTexts(product);
        if (request.getShape() != null) {
            product.setShape(request.getShape());
        }
        product.setLabelColor(normalizeColor(request.getLabelColor()));
        product.setUpdatedAt(OffsetDateTime.now(clock));
        productRepository.flush();
        auditLogService.record(adminId, AuditEntry.of(AuditActionEnum.PRODUCT_UPDATED).target(AuditTargetTypeEnum.PRODUCT,
                product.getId(), product.getName()).details(before.describeChangesTo(ProductState.of(product)))
                .city(product.getCity()));
        log.info("Product updated: productId={}, priceCents={}->{}, active={}, adminId={}",
                productId, oldPriceCents, product.getPriceCents(), product.getActive(), adminId);
        return productMapper.toAdminProductDto(product);
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // The fields an admin edits, copied before the change, so the log can list what changed
    private record ProductState(String name, String style, Integer volumeMl, Long priceCents, Long costCents,
                                Integer lowStockThreshold, Integer sortOrder, Boolean active, ProductShapeEnum shape,
                                String labelColor) {

        static ProductState of(Product product) {
            return new ProductState(product.getName(), product.getStyle(), product.getVolumeMl(), product.getPriceCents(),
                    product.getCostCents(), product.getLowStockThreshold(), product.getSortOrder(), product.getActive(),
                    product.getShape(), product.getLabelColor());
        }

        AuditDetails describeChangesTo(ProductState after) {
            return new AuditDetails()
                    .change("nimi", name, after.name)
                    .change("stiil", style, after.style)
                    .change("maht ml", volumeMl, after.volumeMl)
                    .changeEuro("hind", priceCents, after.priceCents)
                    .changeEuro("ostuhind", costCents, after.costCents)
                    .change("vähese laoseisu piir", lowStockThreshold, after.lowStockThreshold)
                    .change("järjekord", sortOrder, after.sortOrder)
                    .change("müügil", active, after.active)
                    .change("kuju", shapeText(shape), shapeText(after.shape))
                    .change("etiketi värv", labelColor, after.labelColor);
        }
    }

    // 500 ml and more is usually a bottle, less a can; unknown volume a bottle
    private static ProductShapeEnum shapeForVolume(Integer volumeMl) {
        return volumeMl != null && volumeMl < BOTTLE_FROM_ML ? ProductShapeEnum.CAN : ProductShapeEnum.BOTTLE;
    }

    // Stored upper case, so "#2d56a8" and "#2D56A8" are the same colour; empty = none
    private static String normalizeColor(String color) {
        return color == null || color.isBlank() ? null : color.strip().toUpperCase(Locale.ROOT);
    }

    private static String shapeText(ProductShapeEnum shape) {
        return shape == ProductShapeEnum.CAN ? "purk" : "pudel";
    }

    private Product getValidProductBy(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    // JPA checks the version it loaded itself; this compares the version the admin's form was loaded with
    private static void validateVersion(Product product, Long requestVersion) {
        if (!product.getVersion().equals(requestVersion)) {
            throw new ObjectOptimisticLockingFailureException(Product.class, product.getId());
        }
    }

    private static void normalizeTexts(Product product) {
        product.setName(product.getName().strip());
        String style = product.getStyle();
        product.setStyle(style == null || style.isBlank() ? null : style.strip());
    }
}
