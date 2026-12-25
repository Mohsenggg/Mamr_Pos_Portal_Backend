package com.mamr.management_portal_backend.sync.presentation.dto.payload;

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
public class BranchPricePayloadDto {

    private UUID originBranchId;
    private UUID id;
    private UUID branchId;
    private UUID productId;
    private BigDecimal sellingPrice;
    private BigDecimal expectedMarkupPercentage;
    private Long priceVersion;
    private Instant updatedAt;
    private Instant deletedAt;
}
