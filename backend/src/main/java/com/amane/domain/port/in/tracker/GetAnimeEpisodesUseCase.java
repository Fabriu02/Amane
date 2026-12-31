package com.amane.domain.port.in.tracker;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Use case for reading the IMDb-style episode heatmap and paginated episode listing (F-TRK-008, ADR-012).
 */
public interface GetAnimeEpisodesUseCase {

    AnimeEpisodesOverview getAnimeEpisodes(UUID animeId, UUID optionalViewerId, int page, int size);

    record AnimeEpisodesOverview(
            UUID animeId,
            EpisodesSummary summary,
            List<EpisodeHeatmapCell> heatmap,
            EpisodePage page
    ) {
        public AnimeEpisodesOverview {
            heatmap = heatmap == null ? List.of() : List.copyOf(heatmap);
        }
    }

    record EpisodesSummary(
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
    }

    record EpisodeHeatmapCell(
            int episodeNumber,
            String title,
            boolean aired,
            boolean filler,
            boolean recap,
            BigDecimal communityScore,
            long voteCount,
            String confidenceLabel,
            BigDecimal externalScore,
            Integer userScore
    ) {
    }

    record EpisodePage(
            int page,
            int size,
            long totalElements,
            int totalPages,
            List<AnimeEpisodeItem> content
    ) {
        public EpisodePage {
            content = content == null ? List.of() : List.copyOf(content);
        }
    }

    record AnimeEpisodeItem(
            int episodeNumber,
            String title,
            String romanjiTitle,
            LocalDate airedDate,
            boolean aired,
            boolean filler,
            boolean recap,
            BigDecimal communityScore,
            long voteCount,
            String confidenceLabel,
            BigDecimal externalScore,
            Integer userScore
    ) {
    }
}
