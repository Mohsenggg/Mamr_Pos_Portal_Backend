package com.mamr.management_portal_backend.sync.presentation.dto.response;

import com.fasterxml.jackson.databind.JsonNode;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflictStatus;
import com.mamr.management_portal_backend.sync.persistence.model.SyncConflictType;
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
public class SyncConflictDto {

    private UUID id;
    private UUID eventId;
    private UUID branchId;
    private String branchCode;
    private String entityType;
    private UUID entityId;
    private SyncConflictType conflictType;
    private String conflictKey;
    private JsonNode payload;
    private SyncConflictStatus status;
    private Instant createdAt;
    private Instant resolvedAt;
}
