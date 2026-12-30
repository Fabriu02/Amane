package com.amane.domain.port.in.catalog;

import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import java.util.List;

/**
 * Searches the anime catalog by query, format, and genre with L1/L2 cache and degraded fallback (F-TRK-001, ADR-003).
 */
public interface SearchAnimeUseCase {

    AnimeSearchResult search(SearchQuery query);

    /**
     * L2-first autocomplete backed exclusively by PostgreSQL (never consumes AniList quota, ADR-003, F-TRK-001).
     */
    List<Anime> suggest(String query, AnimeFormat format, String genre, int limit);

    /**
     * Lists available catalog genres combining canonical AniList genres with locally persisted ones (F-TRK-001).
     */
    List<String> listAvailableGenres();

    record SearchQuery(
            String q,
            AnimeFormat format,
            String genre,
            int page,
            int size
    ) {
    }

    record AnimeSearchResult(
            List<Anime> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean catalogDegraded
    ) {
    }
}
