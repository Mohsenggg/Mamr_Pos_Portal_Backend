package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductListItemDto {

    private UUID id;
    private String code;
    private String name;
    private String primaryBarcode;
    private String category;
    private String manufacturer;
    private UUID productGroupId;
    private String productGroupName;

    @JsonProperty("isPriceUnified")
    private Boolean isPriceUnified;

    private BigDecimal baseBuyingPrice;
    private BigDecimal baseSellingPrice;
    private BigDecimal expectedMarkupPercentage;
    private String type;
    private String status;
    private long catalogRevision;
    private Instant updatedAt;
}
