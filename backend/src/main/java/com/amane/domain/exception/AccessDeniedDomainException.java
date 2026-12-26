package com.amane.domain.exception;

/**
 * Thrown when account state or privacy policy denies access to a resource (HTTP 403 — ADR-006, ADR-007, RN-024).
 */
public class AccessDeniedDomainException extends AmaneDomainException {

    public AccessDeniedDomainException(String errorCode, String message) {
        super(errorCode, message);
    }
}
