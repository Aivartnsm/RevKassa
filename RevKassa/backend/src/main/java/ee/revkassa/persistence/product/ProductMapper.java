package ee.revkassa.persistence.product;

import ee.revkassa.controller.admin.dashboard.dto.StockCheckStatusEnum;
import ee.revkassa.controller.admin.dashboard.dto.StockToCheckDto;
import ee.revkassa.controller.admin.product.dto.AdminProductDto;
import ee.revkassa.controller.admin.product.dto.ProductCreateRequestDto;
import ee.revkassa.controller.admin.product.dto.ProductUpdateRequestDto;
import ee.revkassa.controller.product.dto.ProductDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.List;

@Mapper(componentModel = "spring", imports = StockCheckStatusEnum.class)
public interface ProductMapper {

    @Mapping(source = "id", target = "id")
    @Mapping(source = "name", target = "name")
    @Mapping(source = "style", target = "style")
    @Mapping(source = "volumeMl", target = "volumeMl")
    @Mapping(source = "priceCents", target = "priceCents")
    @Mapping(source = "stockQty", target = "stockQty")
    @Mapping(source = "imageVersion", target = "imageVersion")
    @Mapping(source = "shape", target = "shape")
    @Mapping(source = "labelColor", target = "labelColor")
    ProductDto toProductDto(Product product);

    List<ProductDto> toProductDtos(List<Product> products);

    @Mapping(source = "id", target = "id")
    @Mapping(source = "name", target = "name")
    @Mapping(source = "style", target = "style")
    @Mapping(source = "volumeMl", target = "volumeMl")
    @Mapping(source = "priceCents", target = "priceCents")
    @Mapping(source = "costCents", target = "costCents")
    @Mapping(source = "stockQty", target = "stockQty")
    @Mapping(source = "lowStockThreshold", target = "lowStockThreshold")
    @Mapping(source = "sortOrder", target = "sortOrder")
    @Mapping(source = "active", target = "active")
    @Mapping(source = "createdAt", target = "createdAt")
    @Mapping(source = "updatedAt", target = "updatedAt")
    @Mapping(source = "version", target = "version")
    @Mapping(source = "imageVersion", target = "imageVersion")
    @Mapping(source = "shape", target = "shape")
    @Mapping(source = "labelColor", target = "labelColor")
    AdminProductDto toAdminProductDto(Product product);

    List<AdminProductDto> toAdminProductDtos(List<Product> products);

    @Mapping(source = "id", target = "productId")
    @Mapping(source = "name", target = "name")
    @Mapping(source = "stockQty", target = "stockQty")
    @Mapping(source = "lowStockThreshold", target = "lowStockThreshold")
    @Mapping(target = "status", expression = "java(product.getStockQty() < 0 ? StockCheckStatusEnum.NEGATIVE : StockCheckStatusEnum.LOW)")
    StockToCheckDto toStockToCheckDto(Product product);

    List<StockToCheckDto> toStockToCheckDtos(List<Product> products);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "city", ignore = true)
    @Mapping(source = "name", target = "name")
    @Mapping(source = "style", target = "style")
    @Mapping(source = "volumeMl", target = "volumeMl")
    @Mapping(source = "priceCents", target = "priceCents")
    @Mapping(source = "costCents", target = "costCents")
    @Mapping(target = "stockQty", ignore = true)
    @Mapping(source = "lowStockThreshold", target = "lowStockThreshold")
    @Mapping(source = "sortOrder", target = "sortOrder")
    @Mapping(source = "active", target = "active")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "imageVersion", ignore = true)
    @Mapping(target = "shape", ignore = true)
    @Mapping(target = "labelColor", ignore = true)
    Product toProduct(ProductCreateRequestDto request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "city", ignore = true)
    @Mapping(source = "name", target = "name")
    @Mapping(source = "style", target = "style")
    @Mapping(source = "volumeMl", target = "volumeMl")
    @Mapping(source = "priceCents", target = "priceCents")
    @Mapping(source = "costCents", target = "costCents")
    @Mapping(target = "stockQty", ignore = true)
    @Mapping(source = "lowStockThreshold", target = "lowStockThreshold")
    @Mapping(source = "sortOrder", target = "sortOrder")
    @Mapping(source = "active", target = "active")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "imageVersion", ignore = true)
    @Mapping(target = "shape", ignore = true)
    @Mapping(target = "labelColor", ignore = true)
    void updateProduct(ProductUpdateRequestDto request, @MappingTarget Product product);
}
