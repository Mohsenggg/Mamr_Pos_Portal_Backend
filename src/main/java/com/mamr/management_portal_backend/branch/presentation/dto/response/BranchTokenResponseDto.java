package com.mamr.management_portal_backend.branch.presentation.dto.response;

import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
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
public class BranchTokenResponseDto {

    private UUID id;
    private String code;
    private String name;
    private String address;
    private String phone;
    private BranchStatus status;
    private Instant lastSyncAt;
    private long lastPulledVersion;
    private String appVersion;
    private Instant createdAt;
    private Instant updatedAt;

    // Plaintext Bearer token returned once on create or rotate-token
    private String apiToken;
}
