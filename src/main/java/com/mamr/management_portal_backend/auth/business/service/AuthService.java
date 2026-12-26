package com.mamr.management_portal_backend.auth.business.service;

import com.mamr.management_portal_backend.auth.business.security.JwtService;
import com.mamr.management_portal_backend.auth.business.security.LoginRateLimiter;
import com.mamr.management_portal_backend.auth.business.security.UserPrincipal;
import com.mamr.management_portal_backend.auth.persistence.model.User;
import com.mamr.management_portal_backend.auth.persistence.repository.UserRepository;
import com.mamr.management_portal_backend.auth.presentation.dto.request.AuthRequestDto;
import com.mamr.management_portal_backend.auth.presentation.dto.request.ChangePasswordRequestDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.AuthResponseDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.TokenExpiryDto;
import com.mamr.management_portal_backend.auth.presentation.dto.response.UserDataDto;
import com.mamr.management_portal_backend.common.business.exception.BadRequestException;
import com.mamr.management_portal_backend.common.business.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;

    // Authenticate portal admin user and issue JWT token

    public AuthResponseDto login(AuthRequestDto request, String clientIp) {
        String normalizedUsername = request.getUsername().trim();
        loginRateLimiter.checkAllowed(clientIp, normalizedUsername);

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedUsername, request.getPassword())
            );
        } catch (AuthenticationException ex) {
            loginRateLimiter.recordFailure(clientIp, normalizedUsername);
            throw ex;
        }

        loginRateLimiter.recordSuccess(clientIp, normalizedUsername);

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        return buildAuthResponse(principal);
    }

    // Rotate password, increment authVersion to revoke prior tokens, and issue a fresh JWT

    @Transactional
    public AuthResponseDto changePassword(UUID userId, ChangePasswordRequestDto request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must differ from current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setAuthVersion(user.getAuthVersion() + 1);
        User saved = userRepository.saveAndFlush(user);

        log.info("Password changed and prior sessions revoked for user '{}'", saved.getUsername());
        return buildAuthResponse(new UserPrincipal(saved));
    }

    // Revoke all active JWTs for the authenticated user

    @Transactional
    public void logoutAll(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        user.setAuthVersion(user.getAuthVersion() + 1);
        userRepository.saveAndFlush(user);
        log.info("Revoked all active sessions for user '{}'", user.getUsername());
    }

    private AuthResponseDto buildAuthResponse(UserPrincipal principal) {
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
