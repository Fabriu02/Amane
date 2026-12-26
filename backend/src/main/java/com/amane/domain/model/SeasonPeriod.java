package com.amane.domain.model;

import java.util.Objects;

/**
 * Immutable value object representing a specific anime broadcast season and year (ADR-004).
 */
public record SeasonPeriod(AnimeSeason season, int year) {

    public SeasonPeriod {
        Objects.requireNonNull(season, "season must not be null");
        if (year < 1900 || year > 3000) {
            throw new IllegalArgumentException("year out of valid range: " + year);
        }
    }
}
