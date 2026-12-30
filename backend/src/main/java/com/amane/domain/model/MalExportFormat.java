package com.amane.domain.model;

import java.util.Locale;

/**
 * Supported export formats for the personal anime list (F-IMP-002, ADR-011).
 */
public enum MalExportFormat {
    MAL_XML,
    MAL_JSON;

    public static MalExportFormat fromQueryParam(String value) {
        if (value == null || value.isBlank()) {
            return MAL_XML;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "mal-xml" -> MAL_XML;
            case "mal-json" -> MAL_JSON;
            default -> throw new IllegalArgumentException("Unsupported export format: " + value);
        };
    }
}
