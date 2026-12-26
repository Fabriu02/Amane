package com.amane.domain.exception;

/**
 * Thrown when a business rule or domain invariant is violated (HTTP 422 — ADR-006, RN-001..043).
 */
public class DomainRuleViolationException extends AmaneDomainException {

    public DomainRuleViolationException(String errorCode, String message) {
        super(errorCode, message);
    }
}
