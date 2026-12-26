package com.amane.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Opt-in email notification preferences for a user (RN-018, F-NTF-002).
 * All categories default strictly to false.
 */
public record NotificationPreferences(
        UUID userId,
        boolean emailRecommendations,
        boolean emailFriendRequests,
        boolean emailSequels,
        Instant updatedAt
) {
    public NotificationPreferences {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public static NotificationPreferences defaultOptOut(UUID userId, Instant now) {
        return new NotificationPreferences(userId, false, false, false, now);
    }
}
