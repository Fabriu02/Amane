package com.amane.domain.port.in.tracker;

import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.ProfileSocialRelationship;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Retrieves a user's public/community profile header, enriched analytics, favorites showcase,
 * recent activity and social compatibility context, enforcing silent 404 on blocks or inactive
 * accounts and strict privacy hiding when RN-024 forbids access (RN-020, RN-024..025, RN-031, ADR-013).
 */
public interface GetPublicUserProfileUseCase {

    PublicUserProfileView getPublicProfile(UUID viewerId, String targetUsername);

    record ScoreBucketView(
            int score,
            int count
    ) {
    }

    record GenreStatView(
            String genre,
            int count,
            int minutesWatched,
            BigDecimal meanScore
    ) {
    }

    record StudioStatView(
            String studio,
            int count,
            BigDecimal meanScore
    ) {
    }

    record FormatStatView(
            AnimeFormat format,
            int count,
            int minutesWatched
    ) {
    }

    record ReleaseDecadeStatView(
            String decade,
            int count,
            BigDecimal meanScore
    ) {
    }

    record UserTrackerStatsView(
            int totalEntries,
            int watchingCount,
            int completedCount,
            int planningCount,
            int onHoldCount,
            int droppedCount,
            int scoredEntriesCount,
            int totalEpisodesWatched,
            int totalMinutesWatched,
            int totalRewatches,
            BigDecimal meanScore,
            BigDecimal completionRatePercent,
            List<ScoreBucketView> scoreDistribution,
            List<GenreStatView> topGenres,
            List<StudioStatView> topStudios,
            List<FormatStatView> formatBreakdown,
            List<ReleaseDecadeStatView> releaseYearBreakdown
    ) {
        public UserTrackerStatsView {
            scoreDistribution = scoreDistribution == null ? List.of() : List.copyOf(scoreDistribution);
            topGenres = topGenres == null ? List.of() : List.copyOf(topGenres);
            topStudios = topStudios == null ? List.of() : List.copyOf(topStudios);
            formatBreakdown = formatBreakdown == null ? List.of() : List.copyOf(formatBreakdown);
            releaseYearBreakdown = releaseYearBreakdown == null ? List.of() : List.copyOf(releaseYearBreakdown);
        }

        public static UserTrackerStatsView empty() {
            return new UserTrackerStatsView(
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    null, null, List.of(), List.of(), List.of(), List.of(), List.of()
            );
        }
    }

    record ProfileSocialContextView(
            ProfileSocialRelationship relationship,
            UUID friendshipId,
            Integer compatibilityPercent,
            int sharedAnimesCount
    ) {
    }

    record ProfileRecentActivityView(
            Anime anime,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            Integer score,
            Instant updatedAt
    ) {
    }

    record PublicUserProfileView(
            String username,
            String bio,
            Visibility listVisibility,
            Instant createdAt,
            boolean canViewContent,
            UserTrackerStatsView stats,
            List<Anime> favorites,
            List<ProfileRecentActivityView> recentActivity,
            ProfileSocialContextView socialContext
    ) {
        public PublicUserProfileView {
            favorites = favorites == null ? List.of() : List.copyOf(favorites);
            recentActivity = recentActivity == null ? List.of() : List.copyOf(recentActivity);
        }
    }
}
