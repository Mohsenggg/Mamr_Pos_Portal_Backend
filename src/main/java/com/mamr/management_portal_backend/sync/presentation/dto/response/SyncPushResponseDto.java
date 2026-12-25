package com.mamr.management_portal_backend.sync.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyncPushResponseDto {

    private Instant serverTimeUtc;

    @Builder.Default
    private List<SyncEventResultDto> results = new ArrayList<>();
}
