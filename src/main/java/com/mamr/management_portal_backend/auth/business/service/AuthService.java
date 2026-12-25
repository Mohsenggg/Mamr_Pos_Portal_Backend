package com.mamr.management_portal_backend.auth.business.service;

import com.mamr.management_portal_backend.auth.business.security.JwtService;
import com.mamr.management_portal_backend.auth.business.security.UserPrincipal;
import com.mamr.management_portal_backend.auth.persistence.model.User;
import com.mamr.management_portal_backend.auth.presentation.dto.request.AuthRequestDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.AuthResponseDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.TokenExpiryDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.UserDataDto;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    // Authenticate portal admin user and issue JWT token

    public AuthResponseDto login(AuthRequestDto request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername().trim(), request.getPassword())
        );

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = principal.getUser();
        TokenExpiryDto tokenWithExpiry = jwtService.generateToken(principal);

        return AuthResponseDto.builder()
                .token(tokenWithExpiry.getToken())
                .user(toUserDataDto(user))
                .expiresIn(tokenWithExpiry.getExpiry())
                .build();
    }

    private UserDataDto toUserDataDto(User user) {
        return UserDataDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .role(user.getRole())
                .build();
    }
}
