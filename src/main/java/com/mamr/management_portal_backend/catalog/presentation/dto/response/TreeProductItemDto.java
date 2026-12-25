package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TreeProductItemDto {

    private UUID id;
    private String sku;
    private String name;
    private UUID productGroupId;
    private BigDecimal baseBuyingPrice;
    private BigDecimal baseSellingPrice;
    private BigDecimal expectedMarkupPercentage;
    private String vendorCode;
    private BigDecimal minStockLevel;
    private BigDecimal maxStockLevel;
    private String type;
    private String status;
}
