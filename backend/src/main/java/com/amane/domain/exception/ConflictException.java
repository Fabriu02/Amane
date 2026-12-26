package com.amane.domain.exception;

/**
 * Thrown on uniqueness violations or optimistic locking concurrency conflicts (HTTP 409 — ADR-006, RN-001, RN-008, RN-016).
 */
public class ConflictException extends AmaneDomainException {

    public ConflictException(String errorCode, String message) {
        super(errorCode, message);
    }
}
