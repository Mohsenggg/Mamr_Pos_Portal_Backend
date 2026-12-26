package com.mamr.management_portal_backend.auth.presentation.controller;

import com.mamr.management_portal_backend.auth.business.security.SecurityUtils;
import com.mamr.management_portal_backend.auth.business.service.AuthService;
import com.mamr.management_portal_backend.auth.presentation.dto.request.AuthRequestDto;
import com.mamr.management_portal_backend.auth.presentation.dto.request.ChangePasswordRequestDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.AuthResponseDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<AuthResponseDto> login(@Valid @RequestBody AuthRequestDto request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.login(request, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/change-password")
    public ResponseEntity<AuthResponseDto> changePassword(Authentication authentication, @Valid @RequestBody ChangePasswordRequestDto request) {
        UUID userId = SecurityUtils.requireUserId(authentication);
        return ResponseEntity.ok(authService.changePassword(userId, request));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(Authentication authentication) {
        UUID userId = SecurityUtils.requireUserId(authentication);
        authService.logoutAll(userId);
        return ResponseEntity.noContent().build();
    }
}
