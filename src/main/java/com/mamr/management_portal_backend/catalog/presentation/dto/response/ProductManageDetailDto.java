package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductManageDetailDto {

    private UUID id;
    private String code;
    private String name;
    private ProductType type;
    private ProductStatus status;

    private BigDecimal baseBuyingPrice;
    private BigDecimal baseSellingPrice;
    private BigDecimal expectedMarkupPercentage;
    private BigDecimal minStockLevel;
    private BigDecimal maxStockLevel;
    private String imageUrl;
    private long catalogRevision;

    private List<ProductBarcodeFormDto> barcodes;
    private UUID categoryId;
    private UUID manufacturerId;
    private List<UUID> supplierIds;
    private UUID productGroupId;
    private String productGroupName;

    @JsonProperty("isPriceUnified")
    private Boolean isPriceUnified;

    private Boolean hasConversion;
    private List<ConversionDto> conversions;

    private Boolean hasMaterials;
    private List<MaterialDto> materials;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConversionDto {

        private UUID parentProductId;
        private String parentProductName;
        private Integer parentQuantity;
        private Integer childQuantity;

        @JsonProperty("isDefault")
        private boolean isDefault;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MaterialDto {

        private UUID productId;
        private BigDecimal quantity;
    }
}
