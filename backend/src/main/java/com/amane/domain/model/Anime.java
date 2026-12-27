package com.amane.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain entity representing an anime in Amane's canonical catalog (ADR-001..005, ADR-009).
 */
public record Anime(
        UUID id,
        String canonicalTitle,
        AnimeFormat format,
        Integer totalEpisodes,
        Integer durationMinutes,
        AiringStatus airingStatus,
        AnimeSeason season,
        Integer seasonYear,
        LocalDate startDate,
        String coverImageUrl,
        BigDecimal globalScore,
        CatalogStatus catalogStatus,
        Instant lastSyncedAt,
        ExternalIds externalIds,
        List<AnimeTitle> titles,
        List<String> genres,
        List<String> studios,
        RewatchMetric rewatchMetric,
        List<Anime> sequels,
        AmaneScoreMetric amaneMetric
) {
    public Anime {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
        Objects.requireNonNull(format, "format must not be null");
        Objects.requireNonNull(airingStatus, "airingStatus must not be null");
        Objects.requireNonNull(catalogStatus, "catalogStatus must not be null");
        Objects.requireNonNull(lastSyncedAt, "lastSyncedAt must not be null");
        externalIds = externalIds == null ? new ExternalIds(null, null) : externalIds;
        titles = titles == null ? List.of() : List.copyOf(titles);
        genres = genres == null ? List.of() : List.copyOf(genres);
        studios = studios == null ? List.of() : List.copyOf(studios);
        rewatchMetric = rewatchMetric == null ? RewatchMetric.empty() : rewatchMetric;
        sequels = sequels == null ? List.of() : List.copyOf(sequels);
        amaneMetric = amaneMetric == null ? AmaneScoreMetric.empty() : amaneMetric;
    }

    public Anime(
            UUID id,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            AiringStatus airingStatus,
            AnimeSeason season,
            Integer seasonYear,
            LocalDate startDate,
            String coverImageUrl,
            BigDecimal globalScore,
            CatalogStatus catalogStatus,
            Instant lastSyncedAt,
            ExternalIds externalIds,
            List<AnimeTitle> titles,
            List<String> genres,
            List<String> studios,
            RewatchMetric rewatchMetric,
            List<Anime> sequels
    ) {
        this(
                id, canonicalTitle, format, totalEpisodes, durationMinutes, airingStatus,
                season, seasonYear, startDate, coverImageUrl, globalScore, catalogStatus,
                lastSyncedAt, externalIds, titles, genres, studios, rewatchMetric, sequels,
                AmaneScoreMetric.empty()
        );
    }

    public String englishTitle() {
        for (AnimeTitle t : titles) {
            if (t.type() == TitleType.ENGLISH && !t.title().isBlank()) {
                return t.title();
            }
        }
        return null;
    }

    /**
     * Checks whether this cached anime has exceeded its L2 PostgreSQL freshness TTL (ADR-003).
     * UNLINKED entries are never refreshed externally (ADR-002).
     */
    public boolean isStale(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (catalogStatus == CatalogStatus.UNLINKED) {
            return false;
        }
        return lastSyncedAt.plus(airingStatus.syncTtl()).isBefore(now);
    }
}
