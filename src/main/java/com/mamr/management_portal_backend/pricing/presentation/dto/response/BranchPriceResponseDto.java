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
public class BranchPriceResponseDto {

    private UUID id;
    private UUID branchId;
    private UUID productId;
    private BigDecimal baseBuyingPrice;
    private BigDecimal baseSellingPrice;
    private BigDecimal actualSellingPrice;
    private BigDecimal expectedMarkupPercentage;
    private PriceSource priceSource;

    @JsonProperty("isCustomOverride")
    private boolean isCustomOverride;

    private long priceVersion;
    private Instant updatedAt;
    private int propagatedSiblingsCount;
}
