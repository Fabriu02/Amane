package com.amane.domain.exception;

import java.util.Objects;

/**
 * Base class for cohesive, low-connascence domain exceptions (ADR-006, Page-Jones principles).
 * Unchecked to integrate cleanly with declarative transaction rollbacks.
 */
public abstract class AmaneDomainException extends RuntimeException {

    private final String errorCode;

    protected AmaneDomainException(String errorCode, String message) {
        super(Objects.requireNonNull(message, "message must not be null"));
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
        if (errorCode.isBlank()) {
            throw new IllegalArgumentException("errorCode must not be blank");
        }
    }

    public String getErrorCode() {
        return errorCode;
    }
}
