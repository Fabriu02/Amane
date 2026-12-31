package com.amane.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Portable GDPR data export snapshot for an active user
 * (F-AUTH-006, F-PRF-002, RN-023, ADR-002, ADR-012, ADR-013).
 */
public record UserDataExport(
        Instant exportedAt,
        User profile,
        NotificationPreferences notificationPreferences,
        List<ExportedAnimeEntry> list,
        List<ExportedFavoriteAnimeItem> favorites,
        List<ExportedEpisodeRating> episodeRatings
) {
    public UserDataExport {
        Objects.requireNonNull(exportedAt, "exportedAt must not be null");
        Objects.requireNonNull(profile, "profile must not be null");
        Objects.requireNonNull(notificationPreferences, "notificationPreferences must not be null");
        list = list == null ? List.of() : List.copyOf(list);
        favorites = favorites == null ? List.of() : List.copyOf(favorites);
        episodeRatings = episodeRatings == null ? List.of() : List.copyOf(episodeRatings);
    }

    public UserDataExport(
            Instant exportedAt,
            User profile,
            NotificationPreferences notificationPreferences,
            List<ExportedAnimeEntry> list,
            List<ExportedEpisodeRating> episodeRatings
    ) {
        this(exportedAt, profile, notificationPreferences, list, List.of(), episodeRatings);
    }

    public UserDataExport(
            Instant exportedAt,
            User profile,
            NotificationPreferences notificationPreferences,
            List<ExportedAnimeEntry> list
    ) {
        this(exportedAt, profile, notificationPreferences, list, List.of(), List.of());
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

    public record ExportedFavoriteAnimeItem(
            int displayOrder,
            UUID animeId,
            String canonicalTitle,
            ExternalIds externalIds
    ) {
        public ExportedFavoriteAnimeItem {
            Objects.requireNonNull(animeId, "animeId must not be null");
            Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
            externalIds = externalIds == null ? new ExternalIds(null, null) : externalIds;
        }
    }

    public record ExportedEpisodeRating(
            UUID animeId,
            String canonicalTitle,
            int episodeNumber,
            int score,
            Instant updatedAt
    ) {
        public ExportedEpisodeRating {
            Objects.requireNonNull(animeId, "animeId must not be null");
            Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
            Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        }
    }
}
