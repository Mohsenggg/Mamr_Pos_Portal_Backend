package com.mamr.management_portal_backend.pricing.presentation.dto.request;

import com.mamr.management_portal_backend.pricing.presentation.dto.ApplyPricingMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
public class ApplyAllPricingRequest {

    @NotNull(message = "Product ID is required")
    private UUID productId;

    @NotNull(message = "Selling price is required")
    @PositiveOrZero(message = "Selling price must be zero or positive")
    private BigDecimal sellingPrice;

    @NotNull(message = "Apply pricing mode is required")
    private ApplyPricingMode mode;

    private Boolean propagateGroupSellingPrice = false;
}
