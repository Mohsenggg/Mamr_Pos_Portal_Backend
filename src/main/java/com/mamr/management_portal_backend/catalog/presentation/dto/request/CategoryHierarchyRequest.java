package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CategoryHierarchyRequest {

    @NotBlank(message = "Category name is required")
    @Size(max = 255)
    private String name;

    @Size(max = 100)
    private String code;
}
