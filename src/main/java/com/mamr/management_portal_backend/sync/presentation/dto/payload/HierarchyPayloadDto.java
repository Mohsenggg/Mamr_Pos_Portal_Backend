package com.mamr.management_portal_backend.sync.presentation.dto.payload;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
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
public class HierarchyPayloadDto {

    private UUID originBranchId;
    private UUID id;
    private String name;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String code;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private UUID categoryId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private UUID brandId;

    @JsonProperty("isPriceUnified")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean isPriceUnified;

    private Instant updatedAt;
    private Instant deletedAt;
}
