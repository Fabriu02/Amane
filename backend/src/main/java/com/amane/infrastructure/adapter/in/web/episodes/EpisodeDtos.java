package com.amane.infrastructure.adapter.in.web.episodes;

import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.AnimeEpisodeItem;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.AnimeEpisodesOverview;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.EpisodeHeatmapCell;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.EpisodePage;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.EpisodesSummary;
import com.amane.domain.port.in.tracker.ManageAnimeEpisodeRatingUseCase.AnimeEpisodeView;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * REST DTOs matching openapi.yaml v1.4.0 episode heatmap and rating schemas
 * (F-TRK-008..009, RN-044..045, ADR-012).
 */
public final class EpisodeDtos {

    private EpisodeDtos() {
    }

    public record RateEpisodeRequest(
            @NotNull(message = "score is required")
            @Min(value = 1, message = "score must be between 1 and 10")
            @Max(value = 10, message = "score must be between 1 and 10")
            Integer score
    ) {
    }

    public record EpisodesOverviewResponse(
            UUID animeId,
            EpisodeSummaryResponse summary,
            List<EpisodeHeatmapCellResponse> heatmap,
            EpisodePageResponse page
    ) {
        public static EpisodesOverviewResponse from(AnimeEpisodesOverview overview) {
            return new EpisodesOverviewResponse(
                    overview.animeId(),
                    EpisodeSummaryResponse.from(overview.summary()),
                    overview.heatmap().stream().map(EpisodeHeatmapCellResponse::from).toList(),
                    EpisodePageResponse.from(overview.page())
            );
        }
    }

    public record EpisodeSummaryResponse(
            Integer totalEpisodes,
            int knownEpisodesCount,
            int airedEpisodesCount,
            int ratedEpisodesCount,
            Integer highestRatedEpisodeNumber,
            BigDecimal highestRatedEpisodeScore,
            Integer lowestRatedEpisodeNumber,
            BigDecimal lowestRatedEpisodeScore,
            boolean catalogDegraded
    ) {
        public static EpisodeSummaryResponse from(EpisodesSummary summary) {
            return new EpisodeSummaryResponse(
                    summary.totalEpisodes(),
                    summary.knownEpisodesCount(),
                    summary.airedEpisodesCount(),
                    summary.ratedEpisodesCount(),
                    summary.highestRatedEpisodeNumber(),
                    summary.highestRatedEpisodeScore(),
                    summary.lowestRatedEpisodeNumber(),
                    summary.lowestRatedEpisodeScore(),
                    summary.catalogDegraded()
            );
        }
    }

    public record EpisodeHeatmapCellResponse(
            int episodeNumber,
            String title,
            boolean aired,
            @JsonProperty("isFiller") boolean filler,
            @JsonProperty("isRecap") boolean recap,
            BigDecimal communityScore,
            long voteCount,
            String confidenceLabel,
            BigDecimal externalScore,
            Integer userScore
    ) {
        public static EpisodeHeatmapCellResponse from(EpisodeHeatmapCell cell) {
            return new EpisodeHeatmapCellResponse(
                    cell.episodeNumber(),
                    cell.title(),
                    cell.aired(),
                    cell.filler(),
                    cell.recap(),
                    cell.communityScore(),
                    cell.voteCount(),
                    cell.confidenceLabel(),
                    cell.externalScore(),
                    cell.userScore()
            );
        }
    }

    public record EpisodePageResponse(
            List<EpisodeItemResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
        public static EpisodePageResponse from(EpisodePage page) {
            return new EpisodePageResponse(
                    page.content().stream().map(EpisodeItemResponse::from).toList(),
                    page.page(),
                    page.size(),
                    page.totalElements(),
                    page.totalPages()
            );
        }
    }

    public record EpisodeItemResponse(
            int episodeNumber,
            String title,
            String romanjiTitle,
            LocalDate airedDate,
            boolean aired,
            @JsonProperty("isFiller") boolean filler,
            @JsonProperty("isRecap") boolean recap,
            BigDecimal communityScore,
            long voteCount,
            String confidenceLabel,
            BigDecimal externalScore,
            Integer userScore
    ) {
        public static EpisodeItemResponse from(AnimeEpisodeItem item) {
            return new EpisodeItemResponse(
                    item.episodeNumber(),
                    item.title(),
                    item.romanjiTitle(),
                    item.airedDate(),
                    item.aired(),
                    item.filler(),
                    item.recap(),
                    item.communityScore(),
                    item.voteCount(),
                    item.confidenceLabel(),
                    item.externalScore(),
                    item.userScore()
            );
        }

        public static EpisodeItemResponse from(AnimeEpisodeView view) {
            return new EpisodeItemResponse(
                    view.episodeNumber(),
                    view.title(),
                    view.romanjiTitle(),
                    view.airedDate(),
                    view.aired(),
                    view.filler(),
                    view.recap(),
                    view.communityScore(),
                    view.voteCount(),
                    view.confidenceLabel(),
                    view.externalScore(),
                    view.userScore()
            );
        }
    }
}
