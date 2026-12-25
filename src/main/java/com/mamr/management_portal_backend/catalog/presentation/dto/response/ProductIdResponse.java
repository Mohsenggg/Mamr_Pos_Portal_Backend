package com.mamr.management_portal_backend.catalog.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.UUID;

@Getter
@AllArgsConstructor
public class ProductIdResponse {

    private final UUID id;
}
