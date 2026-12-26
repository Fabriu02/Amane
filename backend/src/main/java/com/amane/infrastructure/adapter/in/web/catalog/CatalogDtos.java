package com.amane.infrastructure.adapter.in.web.catalog;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.RewatchMetric;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.CatalogFeedResult;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.SeasonalFeedResult;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase.AnimeSearchResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * REST response DTOs matching openapi.yaml Catalog & News schemas (F-TRK-001, F-NOT-001, ADR-003..004).
 */
public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record AnimeSummaryResponse(
            UUID id,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            AiringStatus airingStatus,
            AnimeSeason season,
            Integer seasonYear,
            String coverImageUrl,
            BigDecimal globalScore
    ) {
        public static AnimeSummaryResponse from(Anime anime) {
            return new AnimeSummaryResponse(
                    anime.id(),
                    anime.canonicalTitle(),
                    anime.format(),
                    anime.totalEpisodes(),
                    anime.durationMinutes(),
                    anime.airingStatus(),
                    anime.season(),
                    anime.seasonYear(),
                    anime.coverImageUrl(),
                    anime.globalScore()
            );
        }
    }

    public record AnimeDetailResponse(
            UUID id,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            AiringStatus airingStatus,
            AnimeSeason season,
            Integer seasonYear,
            String coverImageUrl,
            BigDecimal globalScore,
            LocalDate startDate,
            List<String> genres,
            List<String> studios,
            ExternalIds externalIds,
            RewatchMetric rewatchMetric,
            List<AnimeSummaryResponse> sequels
    ) {
        public static AnimeDetailResponse from(Anime anime) {
            return new AnimeDetailResponse(
                    anime.id(),
                    anime.canonicalTitle(),
                    anime.format(),
                    anime.totalEpisodes(),
                    anime.durationMinutes(),
                    anime.airingStatus(),
                    anime.season(),
                    anime.seasonYear(),
                    anime.coverImageUrl(),
                    anime.globalScore(),
                    anime.startDate(),
                    anime.genres(),
                    anime.studios(),
                    anime.externalIds(),
                    anime.rewatchMetric(),
                    anime.sequels().stream().map(AnimeSummaryResponse::from).toList()
            );
        }
    }

    public record AnimeSearchPageResponse(
            List<AnimeSummaryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean catalogDegraded
    ) {
        public static AnimeSearchPageResponse from(AnimeSearchResult result) {
            return new AnimeSearchPageResponse(
                    result.content().stream().map(AnimeSummaryResponse::from).toList(),
                    result.page(),
                    result.size(),
                    result.totalElements(),
                    result.totalPages(),
                    result.catalogDegraded()
            );
        }
    }

    public record CatalogFeedResponse(
            List<AnimeSummaryResponse> items,
            boolean catalogDegraded
    ) {
        public static CatalogFeedResponse from(CatalogFeedResult result) {
            return new CatalogFeedResponse(
                    result.items().stream().map(AnimeSummaryResponse::from).toList(),
                    result.catalogDegraded()
            );
        }
    }

    public record SeasonalFeedResponse(
            AnimeSeason season,
            int seasonYear,
            List<AnimeSummaryResponse> items,
            boolean catalogDegraded
    ) {
        public static SeasonalFeedResponse from(SeasonalFeedResult result) {
            return new SeasonalFeedResponse(
                    result.season(),
                    result.seasonYear(),
                    result.items().stream().map(AnimeSummaryResponse::from).toList(),
                    result.catalogDegraded()
            );
        }
    }
}
