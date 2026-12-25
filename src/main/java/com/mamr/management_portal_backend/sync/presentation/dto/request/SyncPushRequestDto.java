package com.mamr.management_portal_backend.sync.presentation.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyncPushRequestDto {

    @NotNull
    private UUID branchId;

    @NotNull
    private Instant sentAtUtc;

    @NotEmpty
    @Size(max = 200)
    @Valid
    private List<SyncEventRequestDto> events;
}
