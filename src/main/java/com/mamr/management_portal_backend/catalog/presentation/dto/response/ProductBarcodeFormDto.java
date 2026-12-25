package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductBarcodeFormDto {

    private UUID id;
    private String barcode;

    @JsonProperty("isPrimary")
    private boolean isPrimary;
}
