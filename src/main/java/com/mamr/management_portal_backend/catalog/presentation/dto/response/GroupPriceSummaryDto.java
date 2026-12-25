package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupPriceSummaryDto {

    private UUID groupId;
    private String groupName;

    @JsonProperty("isPriceUnified")
    private boolean isPriceUnified;

    private int productCount;

    @Builder.Default
    private List<BigDecimal> distinctSellingPrices = new ArrayList<>();

    private boolean hasPriceDiscrepancy;

    @Builder.Default
    private List<BigDecimal> distinctBuyingPrices = new ArrayList<>();

    private boolean hasBuyingPriceDiscrepancy;
}
