package com.amane.domain.model;

/**
 * Lifecycle states of an Amane user account (ADR-007, RN-016, RN-020..022).
 */
public enum AccountStatus {
    PENDING_ONBOARDING,
    ACTIVE,
    PENDING_DELETION,
    DELETED
}
