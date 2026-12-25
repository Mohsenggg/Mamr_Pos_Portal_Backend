package com.mamr.management_portal_backend.auth.business.security;

import com.mamr.management_portal_backend.auth.persistence.model.Role;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static UUID requireUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            throw new IllegalStateException("Authentication is required");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof UserPrincipal userPrincipal) {
            return userPrincipal.getUserId();
        }
        throw new IllegalStateException("Unexpected authentication principal");
    }

    public static UUID requireCurrentUserId() {
        return requireUserId(SecurityContextHolder.getContext().getAuthentication());
    }

    public static boolean hasRole(Authentication authentication, Role role) {
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            return false;
        }
        String expectedAuthority = "ROLE_" + role.name();
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> expectedAuthority.equals(authority.getAuthority()));
    }

    public static boolean currentUserHasRole(Role role) {
        return hasRole(SecurityContextHolder.getContext().getAuthentication(), role);
    }
}
