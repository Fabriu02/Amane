package com.amane.domain.model;

/**
 * External catalog identifiers for an anime (ADR-002, F-AUTH-006).
 */
public record ExternalIds(
        String anilistId,
        String malId
) {
}
