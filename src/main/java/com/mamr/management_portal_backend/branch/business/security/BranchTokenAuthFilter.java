package com.mamr.management_portal_backend.branch.business.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.common.business.exception.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Intentionally not annotated with @Component so it is never auto-registered in the global Servlet filter chain
@Slf4j
public class BranchTokenAuthFilter extends OncePerRequestFilter {

    public static final String HEADER_BRANCH_ID = "X-Branch-Id";
    public static final String HEADER_APP_VERSION = "X-Branch-App-Version";
    public static final String HEADER_CONTRACT_VERSION = "X-Sync-Contract-Version";
    public static final String SUPPORTED_CONTRACT_VERSION = "1";
    private static final int MAX_APP_VERSION_LENGTH = 50;

    private final BranchRepository branchRepository;
    private final BranchTokenHasher branchTokenHasher;
    private final ObjectMapper objectMapper;

    public BranchTokenAuthFilter(BranchRepository branchRepository, BranchTokenHasher branchTokenHasher, ObjectMapper objectMapper) {
        this.branchRepository = branchRepository;
        this.branchTokenHasher = branchTokenHasher;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        // Step 1: Validate Authorization Bearer token presence
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or missing branch API token", null);
            return;
        }
        String rawToken = authHeader.substring(7).trim();
        if (rawToken.isEmpty()) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or missing branch API token", null);
            return;
        }

        // Step 2: Validate X-Branch-Id UUID format
        String branchIdHeader = request.getHeader(HEADER_BRANCH_ID);
        if (branchIdHeader == null || branchIdHeader.isBlank()) {
            writeError(request, response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Missing required header: " + HEADER_BRANCH_ID, Map.of(HEADER_BRANCH_ID, "must not be blank"));
            return;
        }
        UUID headerBranchId;
        try {
            headerBranchId = UUID.fromString(branchIdHeader.trim());
        } catch (IllegalArgumentException ex) {
            writeError(request, response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid UUID in header: " + HEADER_BRANCH_ID, Map.of(HEADER_BRANCH_ID, "must be a valid UUID"));
            return;
        }

        // Step 3: Validate X-Branch-App-Version and X-Sync-Contract-Version
        String appVersionHeader = request.getHeader(HEADER_APP_VERSION);
        if (appVersionHeader == null || appVersionHeader.isBlank() || appVersionHeader.trim().length() > MAX_APP_VERSION_LENGTH) {
            writeError(request, response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid or missing header: " + HEADER_APP_VERSION, Map.of(HEADER_APP_VERSION, "must be non-blank and at most 50 characters"));
            return;
        }
        String contractVersionHeader = request.getHeader(HEADER_CONTRACT_VERSION);
        if (contractVersionHeader == null || contractVersionHeader.isBlank()) {
            writeError(request, response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Missing required header: " + HEADER_CONTRACT_VERSION, Map.of(HEADER_CONTRACT_VERSION, "must equal 1"));
            return;
        }
        if (!SUPPORTED_CONTRACT_VERSION.equals(contractVersionHeader.trim())) {
            writeError(request, response, HttpStatus.BAD_REQUEST, "UNSUPPORTED_CONTRACT_VERSION", "Unsupported sync contract version: " + contractVersionHeader.trim(), Map.of(HEADER_CONTRACT_VERSION, "must equal 1"));
            return;
        }

        // Step 4: Resolve token ownership in constant time and verify branch ID & ACTIVE status
        String tokenHash = branchTokenHasher.hashToken(rawToken);
        Branch branch = branchRepository.findByApiTokenHash(tokenHash).orElse(null);
        if (branch == null || !branchTokenHasher.matches(rawToken, branch.getApiTokenHash())) {
            SecurityContextHolder.clearContext();
            log.debug("Rejected unknown branch API token on {}", request.getRequestURI());
            writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or missing branch API token", null);
            return;
        }

        if (!branch.getId().equals(headerBranchId)) {
            SecurityContextHolder.clearContext();
            log.warn("Rejected X-Branch-Id mismatch: header={} tokenOwner={}", headerBranchId, branch.getId());
            writeError(request, response, HttpStatus.FORBIDDEN, "FORBIDDEN", "X-Branch-Id does not match authenticated branch token", null);
            return;
        }

        if (branch.getStatus() != BranchStatus.ACTIVE) {
            SecurityContextHolder.clearContext();
            log.warn("Rejected sync request from inactive branch id={} status={}", branch.getId(), branch.getStatus());
            writeError(request, response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Branch is not active", null);
            return;
        }

        // Step 5: Populate BranchPrincipal into SecurityContext
        BranchPrincipal principal = new BranchPrincipal(branch.getId(), branch.getCode(), appVersionHeader.trim());
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_BRANCH"))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String code, String message, Map<String, String> fieldErrors)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiError error = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), code, message, fieldErrors, request.getRequestURI());
        objectMapper.writeValue(response.getWriter(), error);
    }
}
