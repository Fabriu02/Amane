package com.amane.infrastructure.adapter.in.web.tracker;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.ProfileSocialRelationship;
import com.amane.domain.model.ProgressMode;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.FormatStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.GenreStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ProfileRecentActivityView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ProfileSocialContextView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.PublicUserProfileView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ReleaseDecadeStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ScoreBucketView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.StudioStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.UserTrackerStatsView;
import com.amane.domain.port.in.tracker.GetUserAnimeListUseCase.AnimeEntryPageResult;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.AnimeSummaryResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * REST DTOs matching openapi.yaml Tracker & Public Profile schemas (F-TRK-002..007, F-PRF-001..003, ADR-013).
 */
public final class TrackerDtos {

    private TrackerDtos() {
    }

    public record AddAnimeEntryRequest(
            @NotNull(message = "animeId is required")
            UUID animeId,
            @NotNull(message = "status is required")
            WatchStatus status,
            @Min(value = 1, message = "score must be between 1 and 10")
            @Max(value = 10, message = "score must be between 1 and 10")
            Integer score,
            @Size(max = 500, message = "notes must not exceed 500 characters")
            String notes
    ) {
    }

    public static class UpdateAnimeEntryRequest {

        private WatchStatus status;
        private boolean scoreProvided;
        @Min(value = 1, message = "score must be between 1 and 10")
        @Max(value = 10, message = "score must be between 1 and 10")
        private Integer score;
        private boolean notesProvided;
        @Size(max = 500, message = "notes must not exceed 500 characters")
        private String notes;

        public WatchStatus getStatus() {
            return status;
        }

        public void setStatus(WatchStatus status) {
            this.status = status;
        }

        public boolean isScoreProvided() {
            return scoreProvided;
        }

        public Integer getScore() {
            return score;
        }

        public void setScore(Integer score) {
            this.scoreProvided = true;
            this.score = score;
        }

        public boolean isNotesProvided() {
            return notesProvided;
        }

        public String getNotes() {
            return notes;
        }

        public void setNotes(String notes) {
            this.notesProvided = true;
            this.notes = notes;
        }
    }

    public record UpdateProgressRequest(
            @NotNull(message = "mode is required")
            ProgressMode mode,
            @Min(value = 0, message = "episodesWatched must be >= 0")
            Integer episodesWatched
    ) {
    }

    public record AnimeEntryResponse(
            UUID id,
            AnimeSummaryResponse anime,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            boolean rewatchActive,
            Integer score,
            String notes,
            Instant updatedAt
    ) {
        public static AnimeEntryResponse from(TrackedAnimeEntry tracked) {
            AnimeEntry entry = tracked.entry();
            return new AnimeEntryResponse(
                    entry.getId(),
                    AnimeSummaryResponse.from(tracked.anime()),
                    entry.getStatus(),
                    entry.getEpisodesWatched(),
                    entry.getRewatchCount(),
                    entry.isRewatchActive(),
                    entry.getScore(),
                    tracked.includeNotes() ? entry.getNotes() : null,
                    entry.getUpdatedAt()
            );
        }
    }

    public record AnimeEntryPageResponse(
            List<AnimeEntryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
        public static AnimeEntryPageResponse from(AnimeEntryPageResult result) {
            return new AnimeEntryPageResponse(
                    result.content().stream().map(AnimeEntryResponse::from).toList(),
                    result.page(),
                    result.size(),
                    result.totalElements(),
                    result.totalPages()
            );
        }
    }

    public record ScoreBucketResponse(
            int score,
            int count
    ) {
        public static ScoreBucketResponse from(ScoreBucketView view) {
            return new ScoreBucketResponse(view.score(), view.count());
        }
    }

    public record GenreStatResponse(
            String genre,
            int count,
            int minutesWatched,
            BigDecimal meanScore
    ) {
        public static GenreStatResponse from(GenreStatView view) {
            return new GenreStatResponse(view.genre(), view.count(), view.minutesWatched(), view.meanScore());
        }
    }

    public record StudioStatResponse(
            String studio,
            int count,
            BigDecimal meanScore
    ) {
        public static StudioStatResponse from(StudioStatView view) {
            return new StudioStatResponse(view.studio(), view.count(), view.meanScore());
        }
    }

    public record FormatStatResponse(
            AnimeFormat format,
            int count,
            int minutesWatched
    ) {
        public static FormatStatResponse from(FormatStatView view) {
            return new FormatStatResponse(view.format(), view.count(), view.minutesWatched());
        }
    }

    public record ReleaseDecadeStatResponse(
            String decade,
            int count,
            BigDecimal meanScore
    ) {
        public static ReleaseDecadeStatResponse from(ReleaseDecadeStatView view) {
            return new ReleaseDecadeStatResponse(view.decade(), view.count(), view.meanScore());
        }
    }

    public record UserTrackerStatsResponse(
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
            List<ScoreBucketResponse> scoreDistribution,
            List<GenreStatResponse> topGenres,
            List<StudioStatResponse> topStudios,
            List<FormatStatResponse> formatBreakdown,
            List<ReleaseDecadeStatResponse> releaseYearBreakdown
    ) {
        public static UserTrackerStatsResponse from(UserTrackerStatsView stats) {
            return new UserTrackerStatsResponse(
                    stats.totalEntries(),
                    stats.watchingCount(),
                    stats.completedCount(),
                    stats.planningCount(),
                    stats.onHoldCount(),
                    stats.droppedCount(),
                    stats.scoredEntriesCount(),
                    stats.totalEpisodesWatched(),
                    stats.totalMinutesWatched(),
                    stats.totalRewatches(),
                    stats.meanScore(),
                    stats.completionRatePercent(),
                    stats.scoreDistribution().stream().map(ScoreBucketResponse::from).toList(),
                    stats.topGenres().stream().map(GenreStatResponse::from).toList(),
                    stats.topStudios().stream().map(StudioStatResponse::from).toList(),
                    stats.formatBreakdown().stream().map(FormatStatResponse::from).toList(),
                    stats.releaseYearBreakdown().stream().map(ReleaseDecadeStatResponse::from).toList()
            );
        }
    }

    public record ProfileSocialContextResponse(
            ProfileSocialRelationship relationship,
            UUID friendshipId,
            Integer compatibilityPercent,
            int sharedAnimesCount
    ) {
        public static ProfileSocialContextResponse from(ProfileSocialContextView view) {
            return new ProfileSocialContextResponse(
                    view.relationship(),
                    view.friendshipId(),
                    view.compatibilityPercent(),
                    view.sharedAnimesCount()
            );
        }
    }

    public record ProfileRecentActivityResponse(
            AnimeSummaryResponse anime,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            Integer score,
            Instant updatedAt
    ) {
        public static ProfileRecentActivityResponse from(ProfileRecentActivityView view) {
            return new ProfileRecentActivityResponse(
                    AnimeSummaryResponse.from(view.anime()),
                    view.status(),
                    view.episodesWatched(),
                    view.rewatchCount(),
                    view.score(),
                    view.updatedAt()
            );
        }
    }

    public record PublicUserProfileResponse(
            String username,
            String bio,
            Visibility listVisibility,
            Instant createdAt,
            boolean canViewContent,
            UserTrackerStatsResponse stats,
            List<AnimeSummaryResponse> favorites,
            List<ProfileRecentActivityResponse> recentActivity,
            ProfileSocialContextResponse socialContext
    ) {
        public static PublicUserProfileResponse from(PublicUserProfileView view) {
            return new PublicUserProfileResponse(
                    view.username(),
                    view.bio(),
                    view.listVisibility(),
                    view.createdAt(),
                    view.canViewContent(),
                    UserTrackerStatsResponse.from(view.stats()),
                    view.favorites().stream().map(AnimeSummaryResponse::from).toList(),
                    view.recentActivity().stream().map(ProfileRecentActivityResponse::from).toList(),
                    ProfileSocialContextResponse.from(view.socialContext())
            );
        }
    }
}
