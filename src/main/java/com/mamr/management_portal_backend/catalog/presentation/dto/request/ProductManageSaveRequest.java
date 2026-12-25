package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Data
public class ProductManageSaveRequest {

    @Size(max = 100)
    private String code;

    @NotBlank(message = "Product name is required")
    @Size(max = 500)
    private String name;

    private ProductType type;
    private ProductStatus status;

    @JsonAlias("baseBuyingPrice")
    @PositiveOrZero(message = "Buying price must be zero or positive")
    private BigDecimal buyingPrice;

    @JsonAlias("baseSellingPrice")
    @PositiveOrZero(message = "Selling price must be zero or positive")
    private BigDecimal sellingPrice;

    @PositiveOrZero(message = "Minimum stock level must be zero or positive")
    private BigDecimal minStockLevel;

    @PositiveOrZero(message = "Maximum stock level must be zero or positive")
    private BigDecimal maxStockLevel;

    @Size(max = 1000)
    private String imageUrl;

    @Valid
    @NotNull(message = "Barcodes list is required")
    private List<BarcodeInput> barcodes;

    private UUID categoryId;
    private UUID manufacturerId;
    private UUID productGroupId;
    private List<UUID> supplierIds;

    private Boolean hasConversion = false;

    @Valid
    private List<ConversionInput> conversions;

    private Boolean hasMaterials = false;

    @Valid
    private List<MaterialInput> materials;

    private Boolean propagateGroupSellingPrice = false;
    private Boolean recalculateSellingPriceFromMarkup = false;

    @Data
    public static class BarcodeInput {

        private UUID id;

        @NotBlank(message = "Barcode value is required")
        @Size(max = 100)
        private String barcode;

        @JsonProperty("isPrimary")
        @JsonAlias("isDefault")
        private boolean isPrimary;
    }

    @Data
    public static class ConversionInput {

        @NotNull(message = "Parent product ID is required")
        private UUID parentProductId;

        @NotNull(message = "Parent quantity is required")
        @Min(1)
        private Integer parentQuantity;

        @NotNull(message = "Child quantity is required")
        @Min(1)
        private Integer childQuantity;

        @JsonProperty("isDefault")
        private boolean isDefault;
    }

    @Data
    public static class MaterialInput {

        @NotNull(message = "Material product ID is required")
        private UUID productId;

        @NotNull(message = "Material quantity is required")
        @DecimalMin(value = "0.001")
        private BigDecimal quantity;
    }
}
