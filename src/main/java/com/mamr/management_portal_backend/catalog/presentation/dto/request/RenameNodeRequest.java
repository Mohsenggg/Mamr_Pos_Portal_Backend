package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RenameNodeRequest {

    @NotBlank(message = "Name is required")
    @Size(max = 255)
    private String name;
}
