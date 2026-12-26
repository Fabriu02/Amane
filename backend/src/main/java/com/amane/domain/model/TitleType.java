package com.amane.domain.model;

/**
 * Multi-language title types indexed with pg_trgm (ADR-005).
 */
public enum TitleType {
    ROMAJI,
    ENGLISH,
    NATIVE,
    SYNONYM
}
