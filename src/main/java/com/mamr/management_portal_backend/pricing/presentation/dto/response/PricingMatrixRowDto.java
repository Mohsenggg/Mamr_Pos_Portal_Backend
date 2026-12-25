package com.mamr.management_portal_backend.pricing.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.mamr.management_portal_backend.pricing.presentation.dto.PriceSource;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PricingMatrixRowDto {

    private UUID branchId;
    private String branchCode;
    private String branchName;

    private UUID productId;
    private String productCode;
    private String productName;
    private String primaryBarcode;

    private UUID productGroupId;
    private String productGroupName;

    @JsonProperty("isPriceUnified")
    private Boolean isPriceUnified;

    private BigDecimal baseBuyingPrice;
    private BigDecimal baseSellingPrice;
    private BigDecimal globalMarkupPercentage;
    private BigDecimal actualSellingPrice;
    private BigDecimal branchMarkupPercentage;
    private PriceSource priceSource;

    @JsonProperty("isCustomOverride")
    private boolean isCustomOverride;

    private Long priceVersion;
    private Instant updatedAt;
}
