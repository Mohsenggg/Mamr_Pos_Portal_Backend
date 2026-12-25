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
public class BrandTreeNodeDto {

    private UUID id;
    private String code;
    private String name;
    private UUID categoryId;
    private int groupCount;
    private int productCount;

    @Builder.Default
    private List<ProductGroupTreeNodeDto> groups = new ArrayList<>();
}
