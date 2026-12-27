package com.amane.domain.port.in.tracker;

import com.amane.domain.model.Visibility;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Retrieves a user's public/community profile header and aggregated tracker statistics,
 * enforcing silent 404 on blocks or inactive accounts (RN-020, RN-024, RN-031).
 */
public interface GetPublicUserProfileUseCase {

    PublicUserProfileView getPublicProfile(UUID viewerId, String targetUsername);

    record UserTrackerStatsView(
            int totalEntries,
            int watchingCount,
            int completedCount,
            int planningCount,
            int totalEpisodesWatched,
            int totalRewatches,
            BigDecimal meanScore
    ) {
        public static UserTrackerStatsView empty() {
            return new UserTrackerStatsView(0, 0, 0, 0, 0, 0, null);
        }
    }

    record PublicUserProfileView(
            String username,
            String bio,
            Visibility listVisibility,
            Instant createdAt,
            UserTrackerStatsView stats
    ) {
    }
}
