package com.amane.domain.model;

/**
 * Deterministic domain-rule adjustment applied to an imported MAL row (F-IMP-001, ADR-011).
 */
public record MalImportAdjustment(
        String malId,
        String title,
        String ruleCode,
        String detail
) {
}
