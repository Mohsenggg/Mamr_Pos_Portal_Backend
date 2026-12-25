package com.mamr.management_portal_backend.catalog.business.mapper;

import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductCategory;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductConversion;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductManufacturer;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductMaterial;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductSupplier;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductBarcodeFormDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductListItemDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductManageDetailDto;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ReferenceItemDto;
import com.mamr.management_portal_backend.common.business.util.PricingCalculator;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class CatalogMapper {

    // Barcode helper

    public ProductBarcode findPrimaryBarcode(List<ProductBarcode> activeBarcodes) {
        if (activeBarcodes == null || activeBarcodes.isEmpty()) {
            return null;
        }
        for (ProductBarcode barcode : activeBarcodes) {
            if (barcode.isPrimary()) {
                return barcode;
            }
        }
        return activeBarcodes.get(0);
    }

    // Product DTO mappers

    public ProductListItemDto toListItemDto(Product product, List<ProductBarcode> activeBarcodes) {
        ProductBarcode primary = findPrimaryBarcode(activeBarcodes);
        return ProductListItemDto.builder()
                .id(product.getId())
                .code(product.getCode())
                .name(product.getName())
                .primaryBarcode(primary != null ? primary.getBarcode() : null)
                .category(product.getCategory() != null ? product.getCategory().getName() : null)
                .manufacturer(product.getManufacturer() != null ? product.getManufacturer().getName() : null)
                .productGroupId(product.getProductGroup() != null ? product.getProductGroup().getId() : null)
                .productGroupName(product.getProductGroup() != null ? product.getProductGroup().getName() : null)
                .isPriceUnified(product.getProductGroup() != null ? product.getProductGroup().isPriceUnified() : null)
                .baseBuyingPrice(PricingCalculator.normalizeMoney(product.getBaseBuyingPrice()))
                .baseSellingPrice(PricingCalculator.normalizeMoney(product.getBaseSellingPrice()))
                .expectedMarkupPercentage(PricingCalculator.normalizeNullableMoney(product.getExpectedMarkupPercentage()))
                .type(product.getType() != null ? product.getType().getValue() : null)
                .status(product.getStatus() != null ? product.getStatus().getValue() : null)
                .catalogRevision(product.getCatalogRevision())
                .updatedAt(product.getUpdatedAt())
                .build();
    }

    public ProductManageDetailDto toManageDetailDto(Product product, List<ProductBarcode> activeBarcodes, List<ProductConversion> conversions,
                                                    List<ProductMaterial> materials, List<ProductSupplier> suppliers) {
        List<ProductBarcodeFormDto> barcodeDtos = activeBarcodes == null ? Collections.emptyList()
                : activeBarcodes.stream()
                        .map(b -> ProductBarcodeFormDto.builder()
                                .id(b.getId())
                                .barcode(b.getBarcode())
                                .isPrimary(b.isPrimary())
                                .build())
                        .toList();

        List<ProductManageDetailDto.ConversionDto> conversionDtos = conversions == null ? Collections.emptyList()
                : conversions.stream()
                        .map(c -> ProductManageDetailDto.ConversionDto.builder()
                                .parentProductId(c.getParentProduct().getId())
                                .parentProductName(c.getParentProduct().getName())
                                .parentQuantity(c.getParentQuantity())
                                .childQuantity(c.getChildQuantity())
                                .isDefault(c.isDefault())
                                .build())
                        .toList();

        List<ProductManageDetailDto.MaterialDto> materialDtos = materials == null ? Collections.emptyList()
                : materials.stream()
                        .map(m -> ProductManageDetailDto.MaterialDto.builder()
                                .productId(m.getMaterialProduct().getId())
                                .quantity(PricingCalculator.normalizeQuantity(m.getQuantity()))
                                .build())
                        .toList();

        return ProductManageDetailDto.builder()
                .id(product.getId())
                .code(product.getCode())
                .name(product.getName())
                .type(product.getType())
                .status(product.getStatus())
                .baseBuyingPrice(PricingCalculator.normalizeMoney(product.getBaseBuyingPrice()))
                .baseSellingPrice(PricingCalculator.normalizeMoney(product.getBaseSellingPrice()))
                .expectedMarkupPercentage(PricingCalculator.normalizeNullableMoney(product.getExpectedMarkupPercentage()))
                .minStockLevel(PricingCalculator.normalizeNullableQuantity(product.getMinStockLevel()))
                .maxStockLevel(PricingCalculator.normalizeNullableQuantity(product.getMaxStockLevel()))
                .imageUrl(product.getImageUrl())
                .catalogRevision(product.getCatalogRevision())
                .barcodes(barcodeDtos)
                .categoryId(product.getCategory() != null ? product.getCategory().getId() : null)
                .manufacturerId(product.getManufacturer() != null ? product.getManufacturer().getId() : null)
                .supplierIds(suppliers == null ? Collections.emptyList() : suppliers.stream().map(ProductSupplier::getId).toList())
                .productGroupId(product.getProductGroup() != null ? product.getProductGroup().getId() : null)
                .productGroupName(product.getProductGroup() != null ? product.getProductGroup().getName() : null)
                .isPriceUnified(product.getProductGroup() != null ? product.getProductGroup().isPriceUnified() : null)
                .hasConversion(!conversionDtos.isEmpty())
                .conversions(conversionDtos)
                .hasMaterials(!materialDtos.isEmpty())
                .materials(materialDtos)
                .build();
    }

    // Reference lookup mappers

    public ReferenceItemDto toReferenceItem(ProductCategory category) {
        return ReferenceItemDto.builder()
                .id(category.getId())
                .name(category.getName())
                .code(category.getCode())
                .build();
    }

    public ReferenceItemDto toReferenceItem(ProductManufacturer manufacturer) {
        return ReferenceItemDto.builder()
                .id(manufacturer.getId())
                .name(manufacturer.getName())
                .build();
    }

    public ReferenceItemDto toReferenceItem(ProductSupplier supplier) {
        return ReferenceItemDto.builder()
                .id(supplier.getId())
                .name(supplier.getName())
                .build();
    }
}
