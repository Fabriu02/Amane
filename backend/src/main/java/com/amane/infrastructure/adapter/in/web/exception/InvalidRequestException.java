package com.amane.infrastructure.adapter.in.web.exception;

/**
 * Signals a malformed client request (e.g. unsupported query parameter value) mapped to HTTP 400 (ADR-006).
 */
public class InvalidRequestException extends RuntimeException {

    private final String errorCode;

    public InvalidRequestException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
