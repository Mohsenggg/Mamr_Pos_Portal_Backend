package com.mamr.management_portal_backend.sync.presentation.dto.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductUpsertPayloadDto {

    private UUID originBranchId;
    private UUID id;
    private String code;
    private String name;
    private String type;
    private String status;
    private UUID categoryId;
    private UUID productGroupId;
    private UUID manufacturerId;
    private BigDecimal baseBuyingPrice;
    private BigDecimal baseSellingPrice;
    private BigDecimal expectedMarkupPercentage;
    private BigDecimal minStockLevel;
    private BigDecimal maxStockLevel;
    private String imageUrl;
    private Long catalogRevision;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant deletedAt;

    @Builder.Default
    private List<BarcodePayloadDto> barcodes = new ArrayList<>();

    @Builder.Default
    private List<ConversionPayloadDto> conversions = new ArrayList<>();

    @Builder.Default
    private List<MaterialPayloadDto> materials = new ArrayList<>();

    @Builder.Default
    private List<UUID> supplierIds = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BarcodePayloadDto {

        private UUID id;
        private String barcode;

        @JsonProperty("isPrimary")
        private boolean isPrimary;

        private Instant updatedAt;
        private Instant deletedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConversionPayloadDto {

        private UUID id;
        private UUID parentProductId;
        private UUID childProductId;
        private int parentQuantity;
        private int childQuantity;

        @JsonProperty("isDefault")
        private boolean isDefault;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MaterialPayloadDto {

        private UUID id;
        private UUID materialProductId;
        private BigDecimal quantity;
    }
}
