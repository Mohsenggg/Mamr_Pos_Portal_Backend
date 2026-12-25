package com.mamr.management_portal_backend.pricing.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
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
public class BranchPriceCellDto {

    private UUID branchId;
    private String branchCode;
    private String branchName;
    private BranchStatus branchStatus;
    private BigDecimal actualSellingPrice;
    private BigDecimal branchMarkupPercentage;
    private PriceSource priceSource;

    @JsonProperty("isCustomOverride")
    private boolean isCustomOverride;

    private Long priceVersion;
    private Instant updatedAt;
}
