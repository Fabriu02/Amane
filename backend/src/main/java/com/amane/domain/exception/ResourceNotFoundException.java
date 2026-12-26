package com.amane.domain.exception;

/**
 * Thrown when a requested domain resource does not exist or is hidden by silent block (HTTP 404 — ADR-006, RN-031).
 */
public class ResourceNotFoundException extends AmaneDomainException {

    public ResourceNotFoundException(String errorCode, String message) {
        super(errorCode, message);
    }
}
