package com.mamr.management_portal_backend.sync.presentation.dto.response;

import com.fasterxml.jackson.databind.JsonNode;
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
public class SyncChangeDto {

    private Long syncVersion;
    private String entityType;
    private UUID entityId;
    private String operation;
    private UUID targetBranchId;
    private UUID originBranchId;
    private Instant createdAtUtc;
    private JsonNode payload;
}
