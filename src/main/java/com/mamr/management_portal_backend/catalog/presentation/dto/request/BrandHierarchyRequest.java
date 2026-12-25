package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class BrandHierarchyRequest {

    @NotBlank(message = "Brand name is required")
    @Size(max = 255)
    private String name;

    @Size(max = 100)
    private String code;

    @NotNull(message = "Category ID is required")
    private UUID categoryId;
}
