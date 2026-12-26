package com.amane.domain.model;

import java.util.Objects;

/**
 * A localized or alternative title for an anime (ADR-005).
 */
public record AnimeTitle(
        String title,
        TitleType type,
        String languageCode
) {
    public AnimeTitle {
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(type, "type must not be null");
    }
}
