package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class MoveBrandRequest {

    @NotNull(message = "Target category ID is required")
    private UUID targetCategoryId;
}
