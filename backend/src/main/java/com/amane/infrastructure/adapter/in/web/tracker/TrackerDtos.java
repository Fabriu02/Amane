package com.amane.infrastructure.adapter.in.web.tracker;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.ProgressMode;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.PublicUserProfileView;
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
 * REST DTOs matching openapi.yaml Tracker schemas (F-TRK-002..007).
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

    public record UserTrackerStatsResponse(
            int totalEntries,
            int watchingCount,
            int completedCount,
            int planningCount,
            int totalEpisodesWatched,
            int totalRewatches,
            BigDecimal meanScore
    ) {
        public static UserTrackerStatsResponse from(UserTrackerStatsView stats) {
            return new UserTrackerStatsResponse(
                    stats.totalEntries(),
                    stats.watchingCount(),
                    stats.completedCount(),
                    stats.planningCount(),
                    stats.totalEpisodesWatched(),
                    stats.totalRewatches(),
                    stats.meanScore()
            );
        }
    }

    public record PublicUserProfileResponse(
            String username,
            String bio,
            Visibility listVisibility,
            Instant createdAt,
            UserTrackerStatsResponse stats
    ) {
        public static PublicUserProfileResponse from(PublicUserProfileView view) {
            return new PublicUserProfileResponse(
                    view.username(),
                    view.bio(),
                    view.listVisibility(),
                    view.createdAt(),
                    UserTrackerStatsResponse.from(view.stats())
            );
        }
    }
}
