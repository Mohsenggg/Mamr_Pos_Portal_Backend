package com.mamr.management_portal_backend.pricing.presentation.dto.request;

import com.mamr.management_portal_backend.pricing.presentation.dto.PriceSource;
import lombok.Data;

import java.util.UUID;

@Data
public class PricingMatrixFilter {

    private String query;
    private UUID branchId;
    private UUID productId;
    private UUID categoryId;
    private UUID productGroupId;
    private PriceSource priceSource;
}
