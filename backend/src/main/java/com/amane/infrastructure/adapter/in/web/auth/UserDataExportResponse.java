package com.amane.infrastructure.adapter.in.web.auth;

import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.UserDataExport;
import com.amane.domain.model.WatchStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Matches OpenAPI schema UserDataExport (F-AUTH-006, RN-023, ADR-002).
 */
public record UserDataExportResponse(
        Instant exportedAt,
        CurrentUserProfileResponse profile,
        NotificationPreferencesResponse notificationPreferences,
        List<ExportedAnimeEntryResponse> list
) {
    public static UserDataExportResponse from(UserDataExport export) {
        NotificationPreferences prefs = export.notificationPreferences();
        return new UserDataExportResponse(
                export.exportedAt(),
                CurrentUserProfileResponse.from(export.profile()),
                new NotificationPreferencesResponse(
                        prefs.emailRecommendations(),
                        prefs.emailFriendRequests(),
                        prefs.emailSequels()
                ),
                export.list().stream()
                        .map(entry -> new ExportedAnimeEntryResponse(
                                entry.animeId(),
                                entry.canonicalTitle(),
                                entry.externalIds(),
                                entry.status(),
                                entry.episodesWatched(),
                                entry.rewatchCount(),
                                entry.score(),
                                entry.notes(),
                                entry.updatedAt()
                        ))
                        .toList()
        );
    }

    public record NotificationPreferencesResponse(
            boolean emailRecommendations,
            boolean emailFriendRequests,
            boolean emailSequels
    ) {
    }

    public record ExportedAnimeEntryResponse(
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
    }
}
