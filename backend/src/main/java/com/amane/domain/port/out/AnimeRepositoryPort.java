package com.amane.domain.port.out;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.SeasonalSort;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for Amane's L2 PostgreSQL anime catalog in strict 3FN (ADR-002, ADR-005).
 */
public interface AnimeRepositoryPort {

    Optional<Anime> findById(UUID id);

    /**
     * Batch lookup returning hydrated animes keyed by ID (including studios for analytics, ADR-013).
     */
    Map<UUID, Anime> findByIds(Collection<UUID> ids);

    Optional<Anime> findByExternalId(String provider, String externalId);

    /**
     * Batch L2 lookup returning a map keyed by external ID for all known links of a provider
     * (F-IMP-001, ADR-011).
     */
    Map<String, Anime> findByExternalIds(String provider, Collection<String> externalIds);

    /**
     * Creates (idempotently) a local UNLINKED catalog stub linked to a MAL ID when the work is
     * missing from the external catalog or external resolution is degraded (ADR-002, ADR-011).
     */
    Anime createUnlinkedMalStub(
            String malId,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            AiringStatus airingStatus,
            Instant createdAt
    );

    /**
     * Resolves dual identity (ANILIST then MAL), assigns UUIDv7 on insert, and upserts metadata,
     * titles, genres, studios, external IDs, and relations (ADR-002, ADR-005).
     */
    Anime upsertFromExternal(ExternalAnimeData externalData, Instant syncedAt);

    /**
     * Local fallback fuzzy search using PostgreSQL pg_trgm on anime_titles (ADR-003, ADR-005).
     */
    LocalSearchPage searchLocal(String query, AnimeFormat format, String genre, int page, int size);

    /**
     * L2-first autocomplete over canonical and alternate titles without external catalog calls (ADR-003).
     */
    List<Anime> suggestLocal(String query, AnimeFormat format, String genre, int limit);

    /**
     * Lists distinct genre names currently persisted in the L2 catalog.
     */
    List<String> findAllGenreNames();

    /**
     * Local fallback for trending feed ordered by recent Amane activity / global score (ADR-004).
     */
    List<Anime> findLocalTrendingFallback(int limit);

    /**
     * Local fallback for current JST season highlights (ADR-004).
     */
    List<Anime> findLocalSeasonalFallback(AnimeSeason season, int seasonYear, SeasonalSort sort, int limit);

    /**
     * Finds tracked LINKED animes with given airing status whose last_synced_at <= staleBefore (ADR-003).
     */
    List<Anime> findTrackedStaleAnimes(AiringStatus status, Instant staleBefore, int limit);

    /**
     * Queries Top Comunitario de Amane ordered by Bayesian amane_score DESC (ADR-004, ADR-009).
     */
    List<Anime> findCommunityTop(AnimeFormat format, int limit);

    record LocalSearchPage(
            List<Anime> content,
            long totalElements,
            int totalPages
    ) {
    }
}
