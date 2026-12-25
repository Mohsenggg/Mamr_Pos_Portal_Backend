package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class MoveGroupRequest {

    @NotNull(message = "Target brand ID is required")
    private UUID targetBrandId;
}
