package com.mamr.management_portal_backend.pricing.presentation.dto.response;

import com.mamr.management_portal_backend.pricing.presentation.dto.ApplyPricingMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplyAllPricingResponse {

    private ApplyPricingMode mode;
    private BigDecimal sellingPrice;
    private int updatedProductsCount;
    private int clearedOverridesCount;
}
