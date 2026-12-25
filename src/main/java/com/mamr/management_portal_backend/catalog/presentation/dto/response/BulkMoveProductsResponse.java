package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkMoveProductsResponse {

    private int movedCount;
    private UUID targetGroupId;
    private String message;
}
