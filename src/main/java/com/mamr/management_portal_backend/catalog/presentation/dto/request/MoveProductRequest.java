package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class MoveProductRequest {

    @NotNull(message = "Target product group ID is required")
    private UUID targetGroupId;
}
