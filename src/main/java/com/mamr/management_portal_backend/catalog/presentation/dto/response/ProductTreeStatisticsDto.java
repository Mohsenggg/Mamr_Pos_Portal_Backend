package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductTreeStatisticsDto {

    private long totalCategories;
    private long totalBrands;
    private long totalGroups;
    private long totalProducts;
    private long activeProductsCount;
}
