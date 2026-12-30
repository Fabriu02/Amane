package com.amane.domain.model;

import java.util.List;

/**
 * Detailed report returned after importing a MAL-compatible list (F-IMP-001, ADR-011).
 */
public record MalImportReport(
        int totalProcessed,
        int imported,
        int updated,
        int skippedExisting,
        int adjustedByDomainRules,
        int unlinkedStubsCreated,
        List<MalImportAdjustment> adjustments,
        List<MalImportRowError> errors
) {
    public MalImportReport {
        adjustments = adjustments == null ? List.of() : List.copyOf(adjustments);
        errors = errors == null ? List.of() : List.copyOf(errors);
    }
}
