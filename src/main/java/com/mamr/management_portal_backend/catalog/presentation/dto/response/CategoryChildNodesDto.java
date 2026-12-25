package com.mamr.management_portal_backend.catalog.presentation.dto.response;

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
public class CategoryChildNodesDto {

    private UUID categoryId;

    @Builder.Default
    private List<BrandTreeNodeDto> brands = new ArrayList<>();

    @Builder.Default
    private List<ProductGroupTreeNodeDto> directGroups = new ArrayList<>();
}
