package com.amane.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Portable GDPR data export snapshot for an active user (F-AUTH-006, RN-023, ADR-002).
 */
public record UserDataExport(
        Instant exportedAt,
        User profile,
        NotificationPreferences notificationPreferences,
        List<ExportedAnimeEntry> list
) {
    public UserDataExport {
        Objects.requireNonNull(exportedAt, "exportedAt must not be null");
        Objects.requireNonNull(profile, "profile must not be null");
        Objects.requireNonNull(notificationPreferences, "notificationPreferences must not be null");
        list = list == null ? List.of() : List.copyOf(list);
    }

    public record ExportedAnimeEntry(
            UUID animeId,
            String canonicalTitle,
            ExternalIds externalIds,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            Integer score,
            String notes,
            Instant updatedAt
    ) {
        public ExportedAnimeEntry {
            Objects.requireNonNull(animeId, "animeId must not be null");
            Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
            Objects.requireNonNull(externalIds, "externalIds must not be null");
            Objects.requireNonNull(status, "status must not be null");
        }
    }
}
