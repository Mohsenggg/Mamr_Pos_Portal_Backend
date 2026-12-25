package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductGroupTreeNodeDto {

    private UUID id;
    private String code;
    private String name;
    private UUID categoryId;
    private UUID brandId;

    @JsonProperty("isVirtual")
    private boolean isVirtual;

    private int productCount;

    @JsonProperty("isPriceUnified")
    private boolean isPriceUnified;

    @Builder.Default
    private List<TreeProductItemDto> products = new ArrayList<>();
}
