package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.AnimeTitle;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ExternalAnimeData.ExternalAnimeRelation;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.RewatchMetric;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.model.TitleType;
import com.amane.domain.policy.SearchTextNormalizer;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeExternalIdJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeMetricsJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeExternalIdJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeMetricsJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * PostgreSQL 3FN persistence adapter for Amane's L2 anime catalog (ADR-002, ADR-003, ADR-005).
 */
@Component
public class AnimePersistenceAdapter implements AnimeRepositoryPort {

    private static final String PROVIDER_ANILIST = "ANILIST";
    private static final String PROVIDER_MAL = "MAL";
    private static final int BAYESIAN_REGULARIZATION_C = 15;
    private static final int SCORE_REGULARIZATION_C = 10;

    private final AnimeJpaRepository animeJpaRepository;
    private final AnimeExternalIdJpaRepository externalIdJpaRepository;
    private final AnimeMetricsJpaRepository metricsJpaRepository;
    private final IdGeneratorPort idGeneratorPort;
    private final EntityManager entityManager;

    public AnimePersistenceAdapter(
            AnimeJpaRepository animeJpaRepository,
            AnimeExternalIdJpaRepository externalIdJpaRepository,
            AnimeMetricsJpaRepository metricsJpaRepository,
            IdGeneratorPort idGeneratorPort,
            EntityManager entityManager
    ) {
        this.animeJpaRepository = animeJpaRepository;
        this.externalIdJpaRepository = externalIdJpaRepository;
        this.metricsJpaRepository = metricsJpaRepository;
        this.idGeneratorPort = idGeneratorPort;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Anime> findById(UUID id) {
        return animeJpaRepository.findById(id).map(entity -> hydrateAnime(entity, true));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<UUID, Anime> findByIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Set<UUID> idSet = ids.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (idSet.isEmpty()) {
            return Map.of();
        }
        List<AnimeJpaEntity> entities = animeJpaRepository.findAllById(idSet);
        if (entities == null || entities.isEmpty()) {
            return Map.of();
        }
        List<UUID> resolvedIds = entities.stream().map(AnimeJpaEntity::getId).toList();

        Map<UUID, List<AnimeExternalIdJpaEntity>> externalIdsByAnime = new HashMap<>();
        List<AnimeExternalIdJpaEntity> externalLinks = externalIdJpaRepository.findByAnimeIdIn(resolvedIds);
        if (externalLinks != null) {
            for (AnimeExternalIdJpaEntity link : externalLinks) {
                externalIdsByAnime.computeIfAbsent(link.getAnimeId(), key -> new ArrayList<>()).add(link);
            }
        }

        Map<UUID, List<AnimeTitle>> titlesByAnime = new HashMap<>();
        List<?> titleRows = entityManager.createNativeQuery("""
                SELECT anime_id, title, title_type, language_code
                FROM anime_titles
                WHERE anime_id IN (:animeIds)
                """).setParameter("animeIds", resolvedIds).getResultList();
        if (titleRows != null) {
            for (Object rowObject : titleRows) {
                if (rowObject instanceof Object[] row && row.length >= 4 && row[0] instanceof UUID animeId) {
                    titlesByAnime.computeIfAbsent(animeId, key -> new ArrayList<>())
                            .add(new AnimeTitle((String) row[1], TitleType.valueOf((String) row[2]), (String) row[3]));
                }
            }
        }

        Map<UUID, List<String>> genresByAnime = new HashMap<>();
        List<?> genreRows = entityManager.createNativeQuery("""
                SELECT ag.anime_id, g.name
                FROM genres g
                JOIN anime_genres ag ON ag.genre_id = g.id
                WHERE ag.anime_id IN (:animeIds)
                ORDER BY g.name ASC
                """).setParameter("animeIds", resolvedIds).getResultList();
        if (genreRows != null) {
            for (Object rowObject : genreRows) {
                if (rowObject instanceof Object[] row && row.length >= 2 && row[0] instanceof UUID animeId) {
                    genresByAnime.computeIfAbsent(animeId, key -> new ArrayList<>()).add((String) row[1]);
                }
            }
        }

        Map<UUID, List<String>> studiosByAnime = new HashMap<>();
        List<?> studioRows = entityManager.createNativeQuery("""
                SELECT ast.anime_id, s.name
                FROM studios s
                JOIN anime_studios ast ON ast.studio_id = s.id
                WHERE ast.anime_id IN (:animeIds)
                ORDER BY s.name ASC
                """).setParameter("animeIds", resolvedIds).getResultList();
        if (studioRows != null) {
            for (Object rowObject : studioRows) {
                if (rowObject instanceof Object[] row && row.length >= 2 && row[0] instanceof UUID animeId) {
                    studiosByAnime.computeIfAbsent(animeId, key -> new ArrayList<>()).add((String) row[1]);
                }
            }
        }

        Map<UUID, AnimeMetricsJpaEntity> metricsByAnime = new HashMap<>();
        List<AnimeMetricsJpaEntity> metrics = metricsJpaRepository.findAllById(resolvedIds);
        if (metrics != null) {
            for (AnimeMetricsJpaEntity metric : metrics) {
                metricsByAnime.put(metric.getAnimeId(), metric);
            }
        }

        Map<UUID, Anime> result = new LinkedHashMap<>();
        for (AnimeJpaEntity entity : entities) {
            UUID animeId = entity.getId();
            String anilistId = null;
            String malId = null;
            for (AnimeExternalIdJpaEntity ext : externalIdsByAnime.getOrDefault(animeId, List.of())) {
                if (PROVIDER_ANILIST.equals(ext.getProvider())) {
                    anilistId = ext.getExternalId();
                } else if (PROVIDER_MAL.equals(ext.getProvider())) {
                    malId = ext.getExternalId();
                }
            }
            AnimeMetricsJpaEntity metricEntity = metricsByAnime.get(animeId);
            RewatchMetric rewatchMetric = metricEntity == null
                    ? RewatchMetric.empty()
                    : toRewatchMetric(metricEntity);
            AmaneScoreMetric amaneMetric = metricEntity == null
                    ? AmaneScoreMetric.empty()
                    : toAmaneScoreMetric(metricEntity);
            result.put(animeId, new Anime(
                    animeId,
                    entity.getCanonicalTitle(),
                    entity.getFormat(),
                    entity.getTotalEpisodes(),
                    entity.getDurationMinutes(),
                    entity.getAiringStatus(),
                    entity.getSeason(),
                    entity.getSeasonYear() == null ? null : entity.getSeasonYear().intValue(),
                    entity.getStartDate(),
                    entity.getCoverImageUrl(),
                    entity.getGlobalScore(),
                    entity.getCatalogStatus(),
                    entity.getLastSyncedAt(),
                    new ExternalIds(anilistId, malId),
                    titlesByAnime.getOrDefault(animeId, List.of()),
                    genresByAnime.getOrDefault(animeId, List.of()),
                    studiosByAnime.getOrDefault(animeId, List.of()),
                    rewatchMetric,
                    List.of(),
                    amaneMetric
            ));
        }
        return result;
    }

    @Override
    public Optional<Anime> findByExternalId(String provider, String externalId) {
        return externalIdJpaRepository.findByProviderAndExternalId(provider, externalId)
                .flatMap(ext -> animeJpaRepository.findById(ext.getAnimeId()))
                .map(entity -> hydrateAnime(entity, false));
    }

    @Override
    public Map<String, Anime> findByExternalIds(String provider, Collection<String> externalIds) {
        if (externalIds == null || externalIds.isEmpty()) {
            return Map.of();
        }
        List<AnimeExternalIdJpaEntity> links =
                externalIdJpaRepository.findByProviderAndExternalIdIn(provider, externalIds);
        if (links == null || links.isEmpty()) {
            return Map.of();
        }
        Set<UUID> animeIds = links.stream()
                .map(AnimeExternalIdJpaEntity::getAnimeId)
                .collect(Collectors.toSet());
        Map<UUID, AnimeJpaEntity> entitiesById = new LinkedHashMap<>();
        for (AnimeJpaEntity entity : animeJpaRepository.findAllById(animeIds)) {
            entitiesById.put(entity.getId(), entity);
        }
        Map<UUID, Anime> hydratedById = new LinkedHashMap<>();
        for (AnimeJpaEntity entity : entitiesById.values()) {
            hydratedById.put(entity.getId(), hydrateAnime(entity, false));
        }
        Map<String, Anime> result = new LinkedHashMap<>();
        for (AnimeExternalIdJpaEntity link : links) {
            Anime anime = hydratedById.get(link.getAnimeId());
            if (anime != null) {
                result.put(link.getExternalId(), anime);
            }
        }
        return result;
    }

    @Override
    @Transactional
    public Anime createUnlinkedMalStub(
            String malId,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            AiringStatus airingStatus,
            Instant createdAt
    ) {
        Optional<AnimeExternalIdJpaEntity> existingLink =
                externalIdJpaRepository.findByProviderAndExternalId(PROVIDER_MAL, malId);
        if (existingLink.isPresent()) {
            Optional<AnimeJpaEntity> existingAnime = animeJpaRepository.findById(existingLink.get().getAnimeId());
            if (existingAnime.isPresent()) {
                return hydrateAnime(existingAnime.get(), false);
            }
        }

        UUID animeId = idGeneratorPort.nextId();
        String title = (canonicalTitle == null || canonicalTitle.isBlank())
                ? "MAL #" + malId
                : canonicalTitle.trim();
        AnimeFormat effectiveFormat = format == null ? AnimeFormat.TV : format;
        Integer effectiveEpisodes = (totalEpisodes != null && totalEpisodes > 0) ? totalEpisodes : null;
        AiringStatus effectiveAiringStatus = airingStatus != null
                ? airingStatus
                : (effectiveEpisodes != null ? AiringStatus.FINISHED : AiringStatus.AIRING);

        AnimeJpaEntity entity = new AnimeJpaEntity(
                animeId,
                truncate(title, 255),
                effectiveFormat,
                effectiveEpisodes,
                null,
                effectiveAiringStatus,
                null,
                null,
                null,
                null,
                null,
                CatalogStatus.UNLINKED,
                createdAt
        );
        animeJpaRepository.save(entity);
        animeJpaRepository.flush();
        upsertExternalId(animeId, PROVIDER_MAL, malId, createdAt);
        upsertTitles(animeId, List.of(new AnimeTitle(truncate(title, 300), TitleType.ROMAJI, null)));
        return hydrateAnime(entity, false);
    }

    @Override
    @Transactional
    public Anime upsertFromExternal(ExternalAnimeData data, Instant syncedAt) {
        UUID animeId = resolveAnimeId(data.anilistId(), data.malId());
        Short seasonYear = data.seasonYear() == null ? null : data.seasonYear().shortValue();

        AnimeJpaEntity entity = new AnimeJpaEntity(
                animeId,
                truncate(data.canonicalTitle(), 255),
                data.format(),
                data.totalEpisodes(),
                data.durationMinutes(),
                data.airingStatus(),
                data.season(),
                seasonYear,
                data.startDate(),
                truncate(data.coverImageUrl(), 512),
                data.globalScore(),
                CatalogStatus.LINKED,
                syncedAt
        );
        animeJpaRepository.save(entity);
        animeJpaRepository.flush();

        upsertExternalId(animeId, PROVIDER_ANILIST, data.anilistId(), syncedAt);
        if (data.malId() != null && !data.malId().isBlank()) {
            upsertExternalId(animeId, PROVIDER_MAL, data.malId(), syncedAt);
        }

        upsertTitles(animeId, data.titles());
        upsertGenres(animeId, data.genres());
        upsertStudios(animeId, data.studios());
        upsertRelations(animeId, data.relations(), syncedAt);

        return hydrateAnime(entity, true);
    }

    @Override
    @SuppressWarnings("unchecked")
    public LocalSearchPage searchLocal(String query, AnimeFormat format, String genre, int page, int size) {
        String rawQuery = (query == null || query.isBlank()) ? null : query.trim();
        List<String> tokens = rawQuery == null ? List.of() : SearchTextNormalizer.tokens(rawQuery);

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (rawQuery != null) {
            where.append(" AND ( ");
            where.append("""
                    a.canonical_title ILIKE :pattern
                    OR BTRIM(LOWER(REGEXP_REPLACE(a.canonical_title, '[^[:alnum:]]+', ' ', 'g'))) LIKE :normalizedPattern
                    """);
            appendTokenAndClause(where, "a.canonical_title", tokens);
            if (rawQuery.length() >= 3) {
                where.append(" OR word_similarity(:rawQuery, a.canonical_title) > 0.3 ")
                        .append(" OR similarity(a.canonical_title, :rawQuery) > 0.2 ");
            }
            where.append("""
                     OR EXISTS (
                        SELECT 1 FROM anime_titles t
                        WHERE t.anime_id = a.id
                          AND (
                            t.title ILIKE :pattern
                            OR BTRIM(LOWER(REGEXP_REPLACE(t.title, '[^[:alnum:]]+', ' ', 'g'))) LIKE :normalizedPattern
                    """);
            appendTokenAndClause(where, "t.title", tokens);
            if (rawQuery.length() >= 3) {
                where.append(" OR word_similarity(:rawQuery, t.title) > 0.3 ")
                        .append(" OR similarity(t.title, :rawQuery) > 0.2 ");
            }
            where.append(" ) ) ) ");
        }
        if (format != null) {
            where.append(" AND a.format = :format ");
        }
        if (genre != null && !genre.isBlank()) {
            where.append("""
                     AND EXISTS (
                        SELECT 1 FROM anime_genres ag
                        JOIN genres g ON g.id = ag.genre_id
                        WHERE ag.anime_id = a.id AND LOWER(g.name) = LOWER(:genre)
                    )
                    """);
        }

        String orderBy = rawQuery == null
                ? " ORDER BY a.global_score DESC NULLS LAST, a.canonical_title ASC "
                : """
                 ORDER BY
                    CASE
                        WHEN LOWER(a.canonical_title) LIKE :prefixLower
                          OR EXISTS (
                              SELECT 1 FROM anime_titles tp
                              WHERE tp.anime_id = a.id AND LOWER(tp.title) LIKE :prefixLower
                          )
                        THEN 2
                        WHEN BTRIM(LOWER(REGEXP_REPLACE(a.canonical_title, '[^[:alnum:]]+', ' ', 'g'))) LIKE :normPrefix
                        THEN 1
                        ELSE 0
                    END DESC,
                    a.global_score DESC NULLS LAST,
                    a.canonical_title ASC
                """;

        Query countQuery = entityManager.createNativeQuery("SELECT COUNT(*) FROM animes a" + where);
        Query dataQuery = entityManager.createNativeQuery(
                "SELECT a.id FROM animes a" + where + orderBy + " LIMIT :limit OFFSET :offset"
        );

        bindSearchParams(countQuery, rawQuery, tokens, format, genre);
        bindSearchParams(dataQuery, rawQuery, tokens, format, genre);
        if (rawQuery != null) {
            dataQuery.setParameter("prefixLower", rawQuery.toLowerCase(Locale.ROOT) + "%");
            dataQuery.setParameter("normPrefix", SearchTextNormalizer.normalize(rawQuery) + "%");
        }
        dataQuery.setParameter("limit", size);
        dataQuery.setParameter("offset", page * size);

        long total = ((Number) countQuery.getSingleResult()).longValue();
        List<UUID> ids = dataQuery.getResultList();
        List<Anime> content = ids.stream()
                .map(animeJpaRepository::findById)
                .flatMap(Optional::stream)
                .map(entity -> hydrateAnime(entity, false))
                .toList();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new LocalSearchPage(content, total, totalPages);
    }

    @Override
    public List<Anime> suggestLocal(String query, AnimeFormat format, String genre, int limit) {
        return searchLocal(query, format, genre, 0, limit).content();
    }

    @Override
    public List<String> findAllGenreNames() {
        List<?> rows = entityManager.createNativeQuery("SELECT g.name FROM genres g ORDER BY g.name ASC")
                .getResultList();
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private void appendTokenAndClause(StringBuilder sql, String column, List<String> tokens) {
        if (tokens.isEmpty()) {
            return;
        }
        sql.append(" OR ( ");
        for (int i = 0; i < tokens.size(); i++) {
            if (i > 0) {
                sql.append(" AND ");
            }
            sql.append("BTRIM(LOWER(REGEXP_REPLACE(")
                    .append(column)
                    .append(", '[^[:alnum:]]+', ' ', 'g'))) LIKE :tok")
                    .append(i)
                    .append(" ");
        }
        sql.append(" ) ");
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Anime> findLocalTrendingFallback(int limit) {
        String sql = """
                SELECT a.id
                FROM animes a
                LEFT JOIN anime_entries ae
                    ON ae.anime_id = a.id AND ae.updated_at >= NOW() - INTERVAL '7 days'
                GROUP BY a.id, a.global_score
                ORDER BY COUNT(ae.id) DESC, a.global_score DESC NULLS LAST
                LIMIT :limit
                """;
        List<UUID> ids = entityManager.createNativeQuery(sql)
                .setParameter("limit", limit)
                .getResultList();
        return loadHydratedSummaries(ids);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Anime> findLocalSeasonalFallback(AnimeSeason season, int seasonYear, SeasonalSort sort, int limit) {
        String orderBy = sort == SeasonalSort.SCORE
                ? "ORDER BY a.global_score DESC NULLS LAST, a.canonical_title ASC"
                : "ORDER BY COUNT(ae.id) DESC, a.global_score DESC NULLS LAST";
        String sql = """
                SELECT a.id
                FROM animes a
                LEFT JOIN anime_entries ae ON ae.anime_id = a.id
                WHERE a.season = :season AND a.season_year = :seasonYear
                GROUP BY a.id, a.global_score, a.canonical_title
                """ + orderBy + " LIMIT :limit";
        List<UUID> ids = entityManager.createNativeQuery(sql)
                .setParameter("season", season.name())
                .setParameter("seasonYear", seasonYear)
                .setParameter("limit", limit)
                .getResultList();
        return loadHydratedSummaries(ids);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Anime> findTrackedStaleAnimes(AiringStatus status, Instant staleBefore, int limit) {
        String sql = """
                SELECT a.id
                FROM animes a
                WHERE a.catalog_status = 'LINKED'
                  AND a.airing_status = :status
                  AND a.last_synced_at <= :staleBefore
                  AND EXISTS (SELECT 1 FROM anime_entries ae WHERE ae.anime_id = a.id)
                ORDER BY a.last_synced_at ASC
                LIMIT :limit
                """;
        List<UUID> ids = entityManager.createNativeQuery(sql)
                .setParameter("status", status.name())
                .setParameter("staleBefore", staleBefore)
                .setParameter("limit", limit)
                .getResultList();
        return loadHydratedSummaries(ids);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Anime> findCommunityTop(AnimeFormat format, int limit) {
        String formatClause = format == null ? "" : " AND a.format = :format ";
        String sql = """
                SELECT a.id
                FROM animes a
                JOIN anime_metrics am ON am.anime_id = a.id
                WHERE am.amane_score IS NOT NULL
                """ + formatClause + """
                ORDER BY am.amane_score DESC, am.amane_score_count DESC, a.canonical_title ASC
                LIMIT :limit
                """;
        Query q = entityManager.createNativeQuery(sql).setParameter("limit", limit);
        if (format != null) {
            q.setParameter("format", format.name());
        }
        List<UUID> ids = q.getResultList();
        return loadHydratedSummaries(ids);
    }

    private UUID resolveAnimeId(String anilistId, String malId) {
        Optional<AnimeExternalIdJpaEntity> byAnilist =
                externalIdJpaRepository.findByProviderAndExternalId(PROVIDER_ANILIST, anilistId);
        if (byAnilist.isPresent()) {
            return byAnilist.get().getAnimeId();
        }
        if (malId != null && !malId.isBlank()) {
            Optional<AnimeExternalIdJpaEntity> byMal =
                    externalIdJpaRepository.findByProviderAndExternalId(PROVIDER_MAL, malId);
            if (byMal.isPresent()) {
                return byMal.get().getAnimeId();
            }
        }
        return idGeneratorPort.nextId();
    }

    private void upsertExternalId(UUID animeId, String provider, String externalId, Instant syncedAt) {
        entityManager.createNativeQuery("""
                INSERT INTO anime_external_ids (id, anime_id, provider, external_id, synced_at)
                VALUES (:id, :animeId, :provider, :externalId, :syncedAt)
                ON CONFLICT (provider, external_id)
                DO UPDATE SET synced_at = EXCLUDED.synced_at
                """)
                .setParameter("id", idGeneratorPort.nextId())
                .setParameter("animeId", animeId)
                .setParameter("provider", provider)
                .setParameter("externalId", externalId)
                .setParameter("syncedAt", syncedAt)
                .executeUpdate();
    }

    private void upsertTitles(UUID animeId, List<AnimeTitle> titles) {
        for (AnimeTitle title : titles) {
            entityManager.createNativeQuery("""
                    INSERT INTO anime_titles (id, anime_id, title, title_type, language_code)
                    VALUES (:id, :animeId, :title, :titleType, :lang)
                    ON CONFLICT (anime_id, title_type, title) DO NOTHING
                    """)
                    .setParameter("id", idGeneratorPort.nextId())
                    .setParameter("animeId", animeId)
                    .setParameter("title", truncate(title.title(), 300))
                    .setParameter("titleType", title.type().name())
                    .setParameter("lang", title.languageCode())
                    .executeUpdate();
        }
    }

    private void upsertGenres(UUID animeId, List<String> genres) {
        for (String genre : genres) {
            String trimmed = truncate(genre, 64);
            entityManager.createNativeQuery("""
                    INSERT INTO genres (id, name) VALUES (:id, :name)
                    ON CONFLICT (name) DO NOTHING
                    """)
                    .setParameter("id", idGeneratorPort.nextId())
                    .setParameter("name", trimmed)
                    .executeUpdate();
            entityManager.createNativeQuery("""
                    INSERT INTO anime_genres (anime_id, genre_id)
                    SELECT :animeId, id FROM genres WHERE name = :name
                    ON CONFLICT (anime_id, genre_id) DO NOTHING
                    """)
                    .setParameter("animeId", animeId)
                    .setParameter("name", trimmed)
                    .executeUpdate();
        }
    }

    private void upsertStudios(UUID animeId, List<String> studios) {
        for (String studio : studios) {
            String trimmed = truncate(studio, 120);
            entityManager.createNativeQuery("""
                    INSERT INTO studios (id, name) VALUES (:id, :name)
                    ON CONFLICT (name) DO NOTHING
                    """)
                    .setParameter("id", idGeneratorPort.nextId())
                    .setParameter("name", trimmed)
                    .executeUpdate();
            entityManager.createNativeQuery("""
                    INSERT INTO anime_studios (anime_id, studio_id)
                    SELECT :animeId, id FROM studios WHERE name = :name
                    ON CONFLICT (anime_id, studio_id) DO NOTHING
                    """)
                    .setParameter("animeId", animeId)
                    .setParameter("name", trimmed)
                    .executeUpdate();
        }
    }

    private void upsertRelations(UUID sourceAnimeId, List<ExternalAnimeRelation> relations, Instant syncedAt) {
        for (ExternalAnimeRelation rel : relations) {
            UUID targetId = resolveAnimeId(rel.anilistId(), rel.malId());
            if (targetId.equals(sourceAnimeId)) {
                continue;
            }
            Short relSeasonYear = rel.seasonYear() == null ? null : rel.seasonYear().shortValue();
            String relCover = truncate(rel.coverImageUrl(), 512);
            Optional<AnimeJpaEntity> existingOpt = animeJpaRepository.findById(targetId);

            if (existingOpt.isEmpty()) {
                AnimeJpaEntity stub = new AnimeJpaEntity(
                        targetId,
                        truncate(rel.canonicalTitle(), 255),
                        rel.format(),
                        rel.totalEpisodes(),
                        null,
                        rel.airingStatus(),
                        rel.season(),
                        relSeasonYear,
                        null,
                        relCover,
                        rel.globalScore(),
                        CatalogStatus.LINKED,
                        Instant.EPOCH
                );
                animeJpaRepository.save(stub);
                upsertExternalId(targetId, PROVIDER_ANILIST, rel.anilistId(), syncedAt);
                if (rel.malId() != null && !rel.malId().isBlank()) {
                    upsertExternalId(targetId, PROVIDER_MAL, rel.malId(), syncedAt);
                }
                upsertTitles(targetId, rel.titles());
            } else {
                AnimeJpaEntity existing = existingOpt.get();
                boolean wasLegacyUnhydratedStub = existing.getCoverImageUrl() == null
                        && existing.getDurationMinutes() == null
                        && existing.getStartDate() == null;
                boolean canBackfill = (existing.getCoverImageUrl() == null && relCover != null)
                        || (existing.getTotalEpisodes() == null && rel.totalEpisodes() != null)
                        || (existing.getSeason() == null && rel.season() != null)
                        || (existing.getSeasonYear() == null && relSeasonYear != null)
                        || (existing.getGlobalScore() == null && rel.globalScore() != null);

                if (canBackfill || wasLegacyUnhydratedStub) {
                    AnimeJpaEntity enriched = new AnimeJpaEntity(
                            targetId,
                            existing.getCanonicalTitle(),
                            existing.getFormat(),
                            existing.getTotalEpisodes() != null ? existing.getTotalEpisodes() : rel.totalEpisodes(),
                            existing.getDurationMinutes(),
                            rel.airingStatus(),
                            existing.getSeason() != null ? existing.getSeason() : rel.season(),
                            existing.getSeasonYear() != null ? existing.getSeasonYear() : relSeasonYear,
                            existing.getStartDate(),
                            existing.getCoverImageUrl() != null ? existing.getCoverImageUrl() : relCover,
                            existing.getGlobalScore() != null ? existing.getGlobalScore() : rel.globalScore(),
                            existing.getCatalogStatus(),
                            wasLegacyUnhydratedStub ? Instant.EPOCH : existing.getLastSyncedAt()
                    );
                    animeJpaRepository.save(enriched);
                    upsertTitles(targetId, rel.titles());
                }
            }
            entityManager.createNativeQuery("""
                    INSERT INTO anime_relations (source_anime_id, target_anime_id, relation_type)
                    VALUES (:sourceId, :targetId, :relType)
                    ON CONFLICT (source_anime_id, target_anime_id, relation_type) DO NOTHING
                    """)
                    .setParameter("sourceId", sourceAnimeId)
                    .setParameter("targetId", targetId)
                    .setParameter("relType", rel.relationType().name())
                    .executeUpdate();
        }
    }

    private List<Anime> loadHydratedSummaries(List<UUID> ids) {
        return ids.stream()
                .map(animeJpaRepository::findById)
                .flatMap(Optional::stream)
                .map(entity -> hydrateAnime(entity, false))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private Anime hydrateAnime(AnimeJpaEntity entity, boolean includeDetails) {
        UUID animeId = entity.getId();
        List<AnimeExternalIdJpaEntity> extList = externalIdJpaRepository.findByAnimeId(animeId);
        String anilistId = null;
        String malId = null;
        for (AnimeExternalIdJpaEntity ext : extList) {
            if (PROVIDER_ANILIST.equals(ext.getProvider())) {
                anilistId = ext.getExternalId();
            } else if (PROVIDER_MAL.equals(ext.getProvider())) {
                malId = ext.getExternalId();
            }
        }

        List<AnimeTitle> titles = List.of();
        List<String> genres = List.of();
        List<String> studios = List.of();
        // Genres are always hydrated so summaries expose them in search, suggestions, and lists.
        Optional<AnimeMetricsJpaEntity> metricsOpt = metricsJpaRepository.findById(animeId);
        RewatchMetric rewatchMetric = metricsOpt.map(this::toRewatchMetric).orElseGet(RewatchMetric::empty);
        AmaneScoreMetric amaneMetric = metricsOpt.map(this::toAmaneScoreMetric).orElseGet(AmaneScoreMetric::empty);
        List<Anime> sequels = List.of();

        List<?> titleRows = entityManager.createNativeQuery(
                "SELECT title, title_type, language_code FROM anime_titles WHERE anime_id = :animeId"
        ).setParameter("animeId", animeId).getResultList();
        if (titleRows != null && !titleRows.isEmpty()) {
            titles = titleRows.stream()
                    .filter(Object[].class::isInstance)
                    .map(Object[].class::cast)
                    .map(r -> new AnimeTitle((String) r[0], TitleType.valueOf((String) r[1]), (String) r[2]))
                    .toList();
        }

        List<?> genreRows = entityManager.createNativeQuery("""
                SELECT g.name FROM genres g
                JOIN anime_genres ag ON ag.genre_id = g.id
                WHERE ag.anime_id = :animeId
                ORDER BY g.name ASC
                """).setParameter("animeId", animeId).getResultList();
        if (genreRows != null && !genreRows.isEmpty()) {
            genres = genreRows.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
        }

        if (includeDetails) {
            studios = entityManager.createNativeQuery("""
                    SELECT s.name FROM studios s
                    JOIN anime_studios ast ON ast.studio_id = s.id
                    WHERE ast.anime_id = :animeId
                    ORDER BY s.name ASC
                    """).setParameter("animeId", animeId).getResultList();

            List<UUID> sequelIds = entityManager.createNativeQuery("""
                    SELECT target_anime_id
                    FROM anime_relations
                    WHERE source_anime_id = :animeId
                      AND relation_type IN ('PREQUEL', 'SEQUEL', 'SPIN_OFF', 'SIDE_STORY')
                    GROUP BY target_anime_id
                    ORDER BY MIN(CASE relation_type
                        WHEN 'PREQUEL' THEN 1
                        WHEN 'SEQUEL' THEN 2
                        WHEN 'SIDE_STORY' THEN 3
                        ELSE 4
                    END)
                    """).setParameter("animeId", animeId).getResultList();
            sequels = loadHydratedSummaries(sequelIds);
        }

        return new Anime(
                animeId,
                entity.getCanonicalTitle(),
                entity.getFormat(),
                entity.getTotalEpisodes(),
                entity.getDurationMinutes(),
                entity.getAiringStatus(),
                entity.getSeason(),
                entity.getSeasonYear() == null ? null : entity.getSeasonYear().intValue(),
                entity.getStartDate(),
                entity.getCoverImageUrl(),
                entity.getGlobalScore(),
                entity.getCatalogStatus(),
                entity.getLastSyncedAt(),
                new ExternalIds(anilistId, malId),
                titles,
                genres,
                studios,
                rewatchMetric,
                sequels,
                amaneMetric
        );
    }

    private AmaneScoreMetric toAmaneScoreMetric(AnimeMetricsJpaEntity m) {
        if (m.getAmaneScoreCount() == 0 || m.getAmaneScore() == null) {
            return AmaneScoreMetric.empty();
        }
        String label = m.getAmaneScoreCount() < SCORE_REGULARIZATION_C
                ? "IN_CALIBRATION"
                : "REPRESENTATIVE_SAMPLE";
        return new AmaneScoreMetric(m.getAmaneScore(), m.getAmaneScoreCount(), label);
    }

    private RewatchMetric toRewatchMetric(AnimeMetricsJpaEntity m) {
        if (m.getCompletedCount() == 0) {
            return RewatchMetric.empty();
        }
        String label = m.getCompletedCount() < BAYESIAN_REGULARIZATION_C
                ? "IN_CALIBRATION"
                : "REPRESENTATIVE_SAMPLE";
        return new RewatchMetric(m.getRewatchIndex(), m.getCompletedCount(), label);
    }

    private void bindSearchParams(
            Query query,
            String rawQuery,
            List<String> tokens,
            AnimeFormat format,
            String genre
    ) {
        if (rawQuery != null) {
            query.setParameter("pattern", "%" + rawQuery + "%");
            query.setParameter("normalizedPattern", "%" + SearchTextNormalizer.normalize(rawQuery) + "%");
            for (int i = 0; i < tokens.size(); i++) {
                query.setParameter("tok" + i, "%" + tokens.get(i) + "%");
            }
            if (rawQuery.length() >= 3) {
                query.setParameter("rawQuery", rawQuery);
            }
        }
        if (format != null) {
            query.setParameter("format", format.name());
        }
        if (genre != null && !genre.isBlank()) {
            query.setParameter("genre", genre.trim());
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
