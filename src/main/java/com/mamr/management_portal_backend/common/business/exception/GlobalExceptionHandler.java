package com.mamr.management_portal_backend.common.business.exception;

import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // 400 Bad Request handlers

    @ExceptionHandler({BadRequestException.class, BusinessException.class, IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<ApiError> handleBadRequest(RuntimeException ex, HttpServletRequest request) {
        return buildError(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(err -> fieldErrors.putIfAbsent(err.getField(), err.getDefaultMessage()));
        String message = fieldErrors.isEmpty() ? "Validation failed" : fieldErrors.entrySet().iterator().next().getKey() + " " + fieldErrors.entrySet().iterator().next().getValue();
        return buildError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, fieldErrors, request.getRequestURI());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(v -> fieldErrors.putIfAbsent(v.getPropertyPath().toString(), v.getMessage()));
        String message = fieldErrors.isEmpty() ? "Validation failed" : fieldErrors.entrySet().iterator().next().getKey() + " " + fieldErrors.entrySet().iterator().next().getValue();
        return buildError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, fieldErrors, request.getRequestURI());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String message = "Invalid parameter '" + ex.getName() + "': " + ex.getValue();
        return buildError(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", message, null, request.getRequestURI());
    }

    @ExceptionHandler({MissingRequestHeaderException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ApiError> handleMissingInput(Exception ex, HttpServletRequest request) {
        return buildError(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return buildError(HttpStatus.BAD_REQUEST, "MALFORMED_JSON", "Malformed request body or invalid field format", null, request.getRequestURI());
    }

    // 401 Unauthorized & 403 Forbidden handlers

    @ExceptionHandler(SyncAuthenticationException.class)
    public ResponseEntity<ApiError> handleSyncAuth(SyncAuthenticationException ex, HttpServletRequest request) {
        return buildError(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return buildError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleForbidden(AccessDeniedException ex, HttpServletRequest request) {
        return buildError(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage(), null, request.getRequestURI());
    }

    // 404 Not Found handlers

    @ExceptionHandler({ResourceNotFoundException.class, EntityNotFoundException.class})
    public ResponseEntity<ApiError> handleNotFound(RuntimeException ex, HttpServletRequest request) {
        return buildError(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        return buildError(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found: " + request.getRequestURI(), null, request.getRequestURI());
    }

    // 409 Conflict handlers

    @ExceptionHandler({ConflictException.class, EntityExistsException.class})
    public ResponseEntity<ApiError> handleConflict(RuntimeException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        String message = mapConstraintMessage(ex);
        log.warn("Data integrity violation on {}: {}", request.getRequestURI(), message);
        return buildError(HttpStatus.CONFLICT, "DATA_INTEGRITY_CONFLICT", message, null, request.getRequestURI());
    }

    // 429 Too Many Requests handler

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ApiError> handleTooManyRequests(TooManyRequestsException ex, HttpServletRequest request) {
        return buildError(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", ex.getMessage(), null, request.getRequestURI());
    }

    // 500 Fallback handler

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {}", request.getRequestURI(), ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred", null, request.getRequestURI());
    }

    private ResponseEntity<ApiError> buildError(HttpStatus status, String code, String message, Map<String, String> fieldErrors, String path) {
        ApiError error = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), code, message, fieldErrors, path);
        return ResponseEntity.status(status).body(error);
    }

    private String mapConstraintMessage(DataIntegrityViolationException ex) {
        String raw = ex.getMostSpecificCause() != null && ex.getMostSpecificCause().getMessage() != null
                ? ex.getMostSpecificCause().getMessage().toLowerCase()
                : "";
        if (raw.contains("uk_branches_code")) {
            return "Branch code already exists";
        }
        if (raw.contains("uq_product_barcodes_barcode_active")) {
            return "Barcode already exists on an active product";
        }
        if (raw.contains("uq_products_code_active")) {
            return "Product code already exists on an active product";
        }
        if (raw.contains("uk_users_username")) {
            return "Username already exists";
        }
        if (raw.contains("uq_users_email")) {
            return "Email already exists";
        }
        if (raw.contains("uq_product_categories")) {
            return "Category name or code already exists";
        }
        if (raw.contains("uq_product_brands")) {
            return "Brand code already exists";
        }
        if (raw.contains("uq_product_groups")) {
            return "Product group code already exists";
        }
        if (raw.contains("uq_product_manufacturers")) {
            return "Manufacturer name already exists";
        }
        if (raw.contains("uq_product_suppliers")) {
            return "Supplier name already exists";
        }
        if (raw.contains("uk_branch_product_prices_branch_product")) {
            return "Branch price override already exists for this branch and product";
        }
        return "Data conflict or constraint violation";
    }
}
