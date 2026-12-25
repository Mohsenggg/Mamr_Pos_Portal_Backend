package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import lombok.Data;

import java.util.UUID;

@Data
public class TreeSearchFilter {

    private String query;
    private UUID categoryId;
    private UUID brandId;
    private ProductStatus status;
    private Boolean includeProducts = true;
}
