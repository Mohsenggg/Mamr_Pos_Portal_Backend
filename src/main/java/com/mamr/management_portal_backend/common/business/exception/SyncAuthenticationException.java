package com.mamr.management_portal_backend.common.business.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class SyncAuthenticationException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public SyncAuthenticationException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }
}
