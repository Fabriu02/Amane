package com.amane.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Portable, re-importable representation of a personal list entry (F-IMP-002, ADR-011).
 */
public record PortableAnimeListItem(
        UUID animeId,
        String canonicalTitle,
        AnimeFormat format,
        Integer totalEpisodes,
        ExternalIds externalIds,
        WatchStatus status,
        int episodesWatched,
        int rewatchCount,
        Integer score,
        String notes,
        Instant updatedAt
) {
    public PortableAnimeListItem {
        Objects.requireNonNull(animeId, "animeId must not be null");
        Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
        Objects.requireNonNull(format, "format must not be null");
        externalIds = externalIds == null ? new ExternalIds(null, null) : externalIds;
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }
}
