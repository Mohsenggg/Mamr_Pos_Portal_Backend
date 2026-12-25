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
public class CategoryTreeNodeDto {

    private UUID id;
    private String code;
    private String name;

    @JsonProperty("isVirtual")
    private boolean isVirtual;

    private int brandCount;
    private int groupCount;
    private int productCount;

    @Builder.Default
    private List<BrandTreeNodeDto> brands = new ArrayList<>();

    @Builder.Default
    private List<ProductGroupTreeNodeDto> directGroups = new ArrayList<>();
}
