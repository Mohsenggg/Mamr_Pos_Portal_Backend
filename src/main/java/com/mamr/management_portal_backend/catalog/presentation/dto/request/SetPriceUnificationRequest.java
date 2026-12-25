package com.mamr.management_portal_backend.catalog.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SetPriceUnificationRequest {

    @NotNull(message = "isPriceUnified is required")
    @JsonProperty("isPriceUnified")
    private Boolean isPriceUnified;
}
