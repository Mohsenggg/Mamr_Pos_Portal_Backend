package com.mamr.management_portal_backend.sync.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyncEventResultDto {

    private UUID eventId;
    private String status;
    private Long assignedSyncVersion;
    private String errorCode;
    private String message;
}
