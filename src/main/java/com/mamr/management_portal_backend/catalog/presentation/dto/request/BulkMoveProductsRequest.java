package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class BulkMoveProductsRequest {

    @NotEmpty(message = "Product IDs list must not be empty")
    private List<UUID> productIds;

    @NotNull(message = "Target product group ID is required")
    private UUID targetGroupId;
}
