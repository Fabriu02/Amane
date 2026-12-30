package com.amane.domain.model;

/**
 * Collision policy when importing an anime list and an entry already exists (F-IMP-001, RN-001, ADR-011).
 */
public enum ImportConflictPolicy {
    SKIP,
    OVERWRITE
}
