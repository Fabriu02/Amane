package com.amane.domain.port.out;

import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.SeasonalSort;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Outbound port decoupling Amane from any external anime catalog provider (ADR-001, ADR-003, ADR-004).
 */
public interface AnimeCatalogPort {

    ExternalSearchPage search(String query, AnimeFormat format, String genre, int page, int size);

    Optional<ExternalAnimeData> fetchByExternalId(String anilistId);

    /**
     * Resolves multiple MyAnimeList IDs in batched GraphQL queries (max 50 IDs per request),
     * sharing the same rate limiter and resilience policies as the rest of the adapter
     * (F-IMP-001, ADR-003, ADR-011).
     */
    List<ExternalAnimeData> fetchByMalIds(Collection<String> malIds);

    List<ExternalAnimeData> fetchTrending(int limit);

    List<ExternalAnimeData> fetchSeasonal(AnimeSeason season, int seasonYear, SeasonalSort sort, int limit);

    /**
     * Returns true when the external rate-limit budget is too low for background jobs (ADR-003: remaining <= 5).
     */
    boolean shouldPauseBackgroundSync();

    record ExternalSearchPage(
            List<ExternalAnimeData> items,
            long totalElements,
            int totalPages
    ) {
    }
}
