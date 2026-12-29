package com.amane.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Provider-agnostic anime payload returned by AnimeCatalogPort before internal UUIDv7 resolution (ADR-001, ADR-002).
 */
public record ExternalAnimeData(
        String anilistId,
        String malId,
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
        List<AnimeTitle> titles,
        List<String> genres,
        List<String> studios,
        List<ExternalAnimeRelation> relations
) {
    public ExternalAnimeData {
        Objects.requireNonNull(anilistId, "anilistId must not be null");
        Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
        Objects.requireNonNull(format, "format must not be null");
        Objects.requireNonNull(airingStatus, "airingStatus must not be null");
        titles = titles == null ? List.of() : List.copyOf(titles);
        genres = genres == null ? List.of() : List.copyOf(genres);
        studios = studios == null ? List.of() : List.copyOf(studios);
        relations = relations == null ? List.of() : List.copyOf(relations);
    }

    public record ExternalAnimeRelation(
            String anilistId,
            String malId,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            AiringStatus airingStatus,
            AnimeSeason season,
            Integer seasonYear,
            String coverImageUrl,
            BigDecimal globalScore,
            List<AnimeTitle> titles,
            RelationType relationType
    ) {
        public ExternalAnimeRelation {
            Objects.requireNonNull(anilistId, "anilistId must not be null");
            Objects.requireNonNull(canonicalTitle, "canonicalTitle must not be null");
            Objects.requireNonNull(format, "format must not be null");
            Objects.requireNonNull(airingStatus, "airingStatus must not be null");
            Objects.requireNonNull(relationType, "relationType must not be null");
            titles = titles == null ? List.of() : List.copyOf(titles);
        }

        public ExternalAnimeRelation(
                String anilistId,
                String malId,
                String canonicalTitle,
                AnimeFormat format,
                AiringStatus airingStatus,
                RelationType relationType
        ) {
            this(
                    anilistId,
                    malId,
                    canonicalTitle,
                    format,
                    null,
                    airingStatus,
                    null,
                    null,
                    null,
                    null,
                    List.of(),
                    relationType
            );
        }
    }
}
