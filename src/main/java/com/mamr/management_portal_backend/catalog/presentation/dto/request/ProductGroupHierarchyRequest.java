package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class ProductGroupHierarchyRequest {

    @NotBlank(message = "Product group name is required")
    @Size(max = 255)
    private String name;

    @Size(max = 100)
    private String code;

    private UUID categoryId;
    private UUID brandId;

    @JsonProperty("isPriceUnified")
    private Boolean isPriceUnified = false;
}
