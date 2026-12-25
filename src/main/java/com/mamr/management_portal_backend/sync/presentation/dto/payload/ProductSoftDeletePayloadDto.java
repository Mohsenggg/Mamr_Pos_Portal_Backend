package com.mamr.management_portal_backend.sync.presentation.dto.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductSoftDeletePayloadDto {

    private UUID originBranchId;
    private UUID productId;
    private Long catalogRevision;
    private Instant deletedAt;
    private Instant updatedAt;
}
