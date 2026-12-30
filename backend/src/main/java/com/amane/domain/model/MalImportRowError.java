package com.amane.domain.model;

/**
 * Non-fatal per-row error reported during a MAL import without aborting the rest of the file (F-IMP-001, ADR-011).
 */
public record MalImportRowError(
        int rowNumber,
        String malId,
        String title,
        String reason
) {
}
