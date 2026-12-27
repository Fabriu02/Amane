package com.amane.domain.port.in.catalog;

import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.SeasonalSort;
import java.util.List;

/**
 * Retrieves Top 20 global trending, current JST seasonal highlights, and Bayesian Community Top Amane
 * (F-NOT-001, ADR-004, ADR-009).
 */
public interface GetTrendingAndSeasonalUseCase {

    CatalogFeedResult getTrending();

    SeasonalFeedResult getSeasonal(SeasonalSort sort);

    List<Anime> getCommunityTop(AnimeFormat format, int limit);

    record CatalogFeedResult(
            List<Anime> items,
            boolean catalogDegraded
    ) {
    }

    record SeasonalFeedResult(
            AnimeSeason season,
            int seasonYear,
            List<Anime> items,
            boolean catalogDegraded
    ) {
    }
}
