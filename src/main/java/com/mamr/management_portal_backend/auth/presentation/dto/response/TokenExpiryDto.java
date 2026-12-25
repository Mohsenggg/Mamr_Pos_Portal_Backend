package com.mamr.management_portal_backend.auth.presentation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

@Getter
@AllArgsConstructor
public class TokenExpiryDto {

    private final String token;
    private final Instant expiry;
}
