package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import lombok.Data;

import java.util.UUID;

@Data
public class ProductSearchFilter {

    private String query;
    private UUID categoryId;
    private UUID manufacturerId;
    private UUID supplierId;
    private UUID productGroupId;
    private ProductStatus status;
}
