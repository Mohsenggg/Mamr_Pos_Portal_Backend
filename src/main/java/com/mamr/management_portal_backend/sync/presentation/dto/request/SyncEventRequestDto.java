package com.mamr.management_portal_backend.sync.presentation.dto.request;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class SyncEventRequestDto {

    @NotNull
    private UUID eventId;

    @NotBlank
    private String eventType;

    @NotBlank
    private String aggregateType;

    @NotNull
    private UUID aggregateId;

    @NotNull
    private UUID originBranchId;

    @NotNull
    private Instant occurredAtUtc;

    @NotNull
    private JsonNode payload;
}
