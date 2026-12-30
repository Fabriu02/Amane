package com.amane.application.service;

import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.SeasonPeriod;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.port.in.catalog.GetAnimeDetailsUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.AnimeCatalogPort.ExternalSearchPage;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort.LocalSearchPage;
import com.amane.domain.port.out.ClockPort;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates L1 Caffeine caching, L2 PostgreSQL read-through persistence,
 * and automatic degraded fallback when the external catalog is unavailable (ADR-003, ADR-004, F-TRK-001, F-NOT-001).
 */
@Service
public class CatalogService implements
        SearchAnimeUseCase,
        GetAnimeDetailsUseCase,
        GetTrendingAndSeasonalUseCase {

    private static final Logger log = LoggerFactory.getLogger(CatalogService.class);
    private static final int FEED_LIMIT = 20;
    private static final List<String> STANDARD_ANILIST_GENRES = List.of(
            "Action",
            "Adventure",
            "Comedy",
            "Drama",
            "Ecchi",
            "Fantasy",
            "Horror",
            "Mahou Shoujo",
            "Mecha",
            "Music",
            "Mystery",
            "Psychological",
            "Romance",
            "Sci-Fi",
            "Slice of Life",
            "Sports",
            "Supernatural",
            "Thriller"
    );

    private final AnimeCatalogPort animeCatalogPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final ClockPort clockPort;

    public CatalogService(
            AnimeCatalogPort animeCatalogPort,
            AnimeRepositoryPort animeRepositoryPort,
            ClockPort clockPort
    ) {
        this.animeCatalogPort = animeCatalogPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.clockPort = clockPort;
    }

    @Override
    @Transactional
    @Cacheable(
            value = "animeSearchCache",
            key = "(#query.q() ?: '') + '|' + (#query.format() ?: '') + '|' + (#query.genre() ?: '') + '|' + #query.page() + '|' + #query.size()",
            unless = "#result.catalogDegraded()"
    )
    public AnimeSearchResult search(SearchQuery query) {
        String trimmedQ = (query.q() == null || query.q().isBlank()) ? null : query.q().trim();
        String trimmedGenre = (query.genre() == null || query.genre().isBlank()) ? null : query.genre().trim();

        // ADR-003: protect the 25 req/min AniList budget on single-character queries by staying L2-only.
        if (trimmedQ != null && trimmedQ.length() == 1) {
            LocalSearchPage local = animeRepositoryPort.searchLocal(
                    trimmedQ,
                    query.format(),
                    trimmedGenre,
                    query.page(),
                    query.size()
            );
            return new AnimeSearchResult(
                    local.content(),
                    query.page(),
                    query.size(),
                    local.totalElements(),
                    local.totalPages(),
                    false
            );
        }

        Instant now = clockPort.nowUtc();
        try {
            ExternalSearchPage externalPage = animeCatalogPort.search(
                    trimmedQ,
                    query.format(),
                    trimmedGenre,
                    query.page(),
                    query.size()
            );
            List<Anime> synced = externalPage.items().stream()
                    .map(ext -> animeRepositoryPort.upsertFromExternal(ext, now))
                    .toList();
            if (trimmedQ != null && synced.isEmpty()) {
                LocalSearchPage local = animeRepositoryPort.searchLocal(
                        trimmedQ,
                        query.format(),
                        trimmedGenre,
                        query.page(),
                        query.size()
                );
                return new AnimeSearchResult(
                        local.content(),
                        query.page(),
                        query.size(),
                        local.totalElements(),
                        local.totalPages(),
                        false
                );
            }
            return new AnimeSearchResult(
                    synced,
                    query.page(),
                    query.size(),
                    externalPage.totalElements(),
                    externalPage.totalPages(),
                    false
            );
        } catch (RuntimeException ex) {
            log.warn("External catalog search failed, falling back to local PostgreSQL pg_trgm search: {}", ex.getMessage());
            LocalSearchPage local = animeRepositoryPort.searchLocal(
                    trimmedQ,
                    query.format(),
                    trimmedGenre,
                    query.page(),
                    query.size()
            );
            return new AnimeSearchResult(
                    local.content(),
                    query.page(),
                    query.size(),
                    local.totalElements(),
                    local.totalPages(),
                    true
            );
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Anime> suggest(String query, AnimeFormat format, String genre, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String trimmedGenre = (genre == null || genre.isBlank()) ? null : genre.trim();
        return animeRepositoryPort.suggestLocal(query.trim(), format, trimmedGenre, limit);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "trendingSeasonCache", key = "'CATALOG_GENRES'")
    public List<String> listAvailableGenres() {
        Map<String, String> merged = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String canonical : STANDARD_ANILIST_GENRES) {
            merged.putIfAbsent(canonical, canonical);
        }
        List<String> localGenres = animeRepositoryPort.findAllGenreNames();
        if (localGenres != null) {
            for (String genre : localGenres) {
                if (genre != null && !genre.isBlank()) {
                    merged.putIfAbsent(genre.trim(), genre.trim());
                }
            }
        }
        return merged.values().stream().toList();
    }

    @Override
    @Transactional
    public Anime getById(UUID animeId) {
        Anime anime = animeRepositoryPort.findById(animeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ANIME_NOT_FOUND",
                        "Anime not found: " + animeId
                ));

        Instant now = clockPort.nowUtc();
        String anilistId = anime.externalIds().anilistId();
        boolean needsRefresh = anime.isStale(now) || requiresRelationOrStubHydration(anime, now);
        if (needsRefresh && anilistId != null && !anilistId.isBlank()) {
            try {
                Optional<ExternalAnimeData> refreshed = animeCatalogPort.fetchByExternalId(anilistId);
                if (refreshed.isPresent()) {
                    return animeRepositoryPort.upsertFromExternal(refreshed.get(), now);
                }
            } catch (RuntimeException ex) {
                log.warn("Stale-if-error fallback serving cached animeId={}: {}", animeId, ex.getMessage());
            }
        }
        return anime;
    }

    private boolean requiresRelationOrStubHydration(Anime anime, Instant now) {
        if (anime.catalogStatus() != CatalogStatus.LINKED) {
            return false;
        }
        boolean isLegacyUnhydratedStub = anime.coverImageUrl() == null
                && anime.durationMinutes() == null
                && anime.genres().isEmpty()
                && anime.studios().isEmpty();
        if (isLegacyUnhydratedStub) {
            return true;
        }
        boolean hasRelatedWithoutCover = anime.sequels().stream()
                .anyMatch(rel -> rel.coverImageUrl() == null);
        return hasRelatedWithoutCover
                && Duration.between(anime.lastSyncedAt(), now).compareTo(Duration.ofMinutes(5)) > 0;
    }

    @Override
    @Transactional
    @Cacheable(
            value = "trendingSeasonCache",
            key = "'TRENDING'",
            unless = "#result.catalogDegraded()"
    )
    public CatalogFeedResult getTrending() {
        Instant now = clockPort.nowUtc();
        try {
            List<Anime> synced = animeCatalogPort.fetchTrending(FEED_LIMIT).stream()
                    .map(ext -> animeRepositoryPort.upsertFromExternal(ext, now))
                    .toList();
            return new CatalogFeedResult(synced, false);
        } catch (RuntimeException ex) {
            log.warn("External trending fetch failed, falling back to local catalog: {}", ex.getMessage());
            return new CatalogFeedResult(animeRepositoryPort.findLocalTrendingFallback(FEED_LIMIT), true);
        }
    }

    @Override
    @Transactional
    @Cacheable(
            value = "trendingSeasonCache",
            key = "'SEASONAL:' + #sort.name()",
            unless = "#result.catalogDegraded()"
    )
    public SeasonalFeedResult getSeasonal(SeasonalSort sort) {
        SeasonalSort effectiveSort = sort == null ? SeasonalSort.POPULARITY : sort;
        SeasonPeriod currentSeason = clockPort.currentAnimeSeason();
        Instant now = clockPort.nowUtc();
        try {
            List<Anime> synced = animeCatalogPort.fetchSeasonal(
                    currentSeason.season(),
                    currentSeason.year(),
                    effectiveSort,
                    FEED_LIMIT
            ).stream()
                    .map(ext -> animeRepositoryPort.upsertFromExternal(ext, now))
                    .toList();
            return new SeasonalFeedResult(currentSeason.season(), currentSeason.year(), synced, false);
        } catch (RuntimeException ex) {
            log.warn("External seasonal fetch failed, falling back to local catalog: {}", ex.getMessage());
            List<Anime> fallback = animeRepositoryPort.findLocalSeasonalFallback(
                    currentSeason.season(),
                    currentSeason.year(),
                    effectiveSort,
                    FEED_LIMIT
            );
            return new SeasonalFeedResult(currentSeason.season(), currentSeason.year(), fallback, true);
        }
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(
            value = "trendingSeasonCache",
            key = "'TOP_AMANE:' + (#format ?: 'ALL') + ':' + #limit"
    )
    public List<Anime> getCommunityTop(AnimeFormat format, int limit) {
        return animeRepositoryPort.findCommunityTop(format, limit);
    }
}
