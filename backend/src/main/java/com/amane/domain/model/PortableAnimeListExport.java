package com.amane.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Portable JSON export payload for a user's anime list (F-IMP-002, ADR-011).
 */
public record PortableAnimeListExport(
        Instant exportedAt,
        String username,
        int totalEntries,
        List<PortableAnimeListItem> items
) {
    public PortableAnimeListExport {
        Objects.requireNonNull(exportedAt, "exportedAt must not be null");
        Objects.requireNonNull(username, "username must not be null");
        items = items == null ? List.of() : List.copyOf(items);
    }
}
