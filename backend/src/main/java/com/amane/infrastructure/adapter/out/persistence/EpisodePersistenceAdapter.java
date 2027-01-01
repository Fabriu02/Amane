package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.AnimeEpisode;
import com.amane.domain.model.AnimeEpisodeRating;
import com.amane.domain.model.ExternalEpisodeData;
import com.amane.domain.port.out.AnimeEpisodeRatingRepositoryPort;
import com.amane.domain.port.out.AnimeEpisodeRepositoryPort;
import com.amane.domain.port.out.IdGeneratorPort;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * PostgreSQL persistence adapter for canonical anime episodes and per-episode community ratings,
 * using upserts to preserve existing ratings (ON DELETE CASCADE) and indexed aggregation queries (ADR-012, ADR-005).
 */
@Component
@Transactional(readOnly = true)
public class EpisodePersistenceAdapter implements AnimeEpisodeRepositoryPort, AnimeEpisodeRatingRepositoryPort {

    private final EntityManager entityManager;
    private final IdGeneratorPort idGeneratorPort;

    public EpisodePersistenceAdapter(EntityManager entityManager, IdGeneratorPort idGeneratorPort) {
        this.entityManager = entityManager;
        this.idGeneratorPort = idGeneratorPort;
    }

    @Override
    public Optional<Instant> findEpisodesSyncedAt(UUID animeId) {
        List<?> rows = entityManager.createNativeQuery(
                        "SELECT episodes_synced_at FROM animes WHERE id = :animeId")
                .setParameter("animeId", animeId)
                .getResultList();
        if (rows == null || rows.isEmpty() || rows.getFirst() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(toInstant(rows.getFirst()));
    }

    @Override
    @Transactional
    public void updateEpisodesSyncedAt(UUID animeId, Instant syncedAt) {
        entityManager.createNativeQuery(
                        "UPDATE animes SET episodes_synced_at = :syncedAt WHERE id = :animeId")
                .setParameter("syncedAt", syncedAt)
                .setParameter("animeId", animeId)
                .executeUpdate();
    }

    @Override
    public List<AnimeEpisode> findAllByAnimeIdOrderByNumber(UUID animeId) {
        List<?> result = entityManager.createNativeQuery("""
                SELECT id, anime_id, episode_number, title, romanji_title, aired_date,
                       is_filler, is_recap, external_score, synced_at
                FROM anime_episodes
                WHERE anime_id = :animeId
                ORDER BY episode_number ASC
                """).setParameter("animeId", animeId).getResultList();
        if (result == null || result.isEmpty()) {
            return List.of();
        }
        List<AnimeEpisode> episodes = new ArrayList<>();
        for (Object row : result) {
            if (row instanceof Object[] columns) {
                episodes.add(toEpisode(columns));
            }
        }
        return episodes;
    }

    @Override
    public Optional<AnimeEpisode> findByAnimeIdAndNumber(UUID animeId, int episodeNumber) {
        List<?> result = entityManager.createNativeQuery("""
                SELECT id, anime_id, episode_number, title, romanji_title, aired_date,
                       is_filler, is_recap, external_score, synced_at
                FROM anime_episodes
                WHERE anime_id = :animeId AND episode_number = :episodeNumber
                """)
                .setParameter("animeId", animeId)
                .setParameter("episodeNumber", episodeNumber)
                .getResultList();
        if (result == null || result.isEmpty()) {
            return Optional.empty();
        }
        Object row = result.getFirst();
        if (row instanceof Object[] columns) {
            return Optional.of(toEpisode(columns));
        }
        return Optional.empty();
    }

    @Override
    @Transactional
    public List<AnimeEpisode> upsertEpisodes(UUID animeId, List<ExternalEpisodeData> episodes, Instant syncedAt) {
        if (episodes != null) {
            for (ExternalEpisodeData episode : episodes) {
                if (episode == null || episode.episodeNumber() <= 0) {
                    continue;
                }
                entityManager.createNativeQuery("""
                        INSERT INTO anime_episodes (
                            id, anime_id, episode_number, title, romanji_title, aired_date,
                            is_filler, is_recap, external_score, synced_at
                        )
                        VALUES (
                            :id, :animeId, :episodeNumber,
                            CAST(:title AS VARCHAR(300)),
                            CAST(:romanjiTitle AS VARCHAR(300)),
                            CAST(:airedDate AS DATE),
                            :filler, :recap,
                            CAST(:externalScore AS NUMERIC(4,2)),
                            :syncedAt
                        )
                        ON CONFLICT (anime_id, episode_number)
                        DO UPDATE SET
                            title = COALESCE(EXCLUDED.title, anime_episodes.title),
                            romanji_title = COALESCE(EXCLUDED.romanji_title, anime_episodes.romanji_title),
                            aired_date = COALESCE(EXCLUDED.aired_date, anime_episodes.aired_date),
                            is_filler = CASE
                                WHEN EXCLUDED.title IS NULL
                                 AND EXCLUDED.romanji_title IS NULL
                                 AND EXCLUDED.aired_date IS NULL
                                 AND EXCLUDED.external_score IS NULL
                                 AND NOT EXCLUDED.is_filler
                                THEN anime_episodes.is_filler
                                ELSE EXCLUDED.is_filler
                            END,
                            is_recap = CASE
                                WHEN EXCLUDED.title IS NULL
                                 AND EXCLUDED.romanji_title IS NULL
                                 AND EXCLUDED.aired_date IS NULL
                                 AND EXCLUDED.external_score IS NULL
                                 AND NOT EXCLUDED.is_recap
                                THEN anime_episodes.is_recap
                                ELSE EXCLUDED.is_recap
                            END,
                            external_score = COALESCE(EXCLUDED.external_score, anime_episodes.external_score),
                            synced_at = EXCLUDED.synced_at
                        """)
                        .setParameter("id", idGeneratorPort.nextId())
                        .setParameter("animeId", animeId)
                        .setParameter("episodeNumber", episode.episodeNumber())
                        .setParameter("title", truncate(episode.title(), 300))
                        .setParameter("romanjiTitle", truncate(episode.romanjiTitle(), 300))
                        .setParameter("airedDate", episode.airedDate() == null ? null : episode.airedDate().toString())
                        .setParameter("filler", episode.filler())
                        .setParameter("recap", episode.recap())
                        .setParameter("externalScore", episode.externalScore() == null ? null : episode.externalScore().toPlainString())
                        .setParameter("syncedAt", syncedAt)
                        .executeUpdate();
            }
        }
        return findAllByAnimeIdOrderByNumber(animeId);
    }

    @Override
    @Transactional
    public AnimeEpisodeRating saveOrUpdate(UUID userId, UUID animeId, int episodeNumber, int score, Instant now) {
        UUID ratingId = idGeneratorPort.nextId();
        entityManager.createNativeQuery("""
                INSERT INTO anime_episode_ratings (
                    id, user_id, anime_id, episode_number, score, created_at, updated_at
                )
                VALUES (
                    :id, :userId, :animeId, :episodeNumber, :score, :createdAt, :updatedAt
                )
                ON CONFLICT (user_id, anime_id, episode_number)
                DO UPDATE SET
                    score = EXCLUDED.score,
                    updated_at = EXCLUDED.updated_at
                """)
                .setParameter("id", ratingId)
                .setParameter("userId", userId)
                .setParameter("animeId", animeId)
                .setParameter("episodeNumber", episodeNumber)
                .setParameter("score", score)
                .setParameter("createdAt", now)
                .setParameter("updatedAt", now)
                .executeUpdate();

        List<?> rows = entityManager.createNativeQuery("""
                SELECT id, created_at, updated_at
                FROM anime_episode_ratings
                WHERE user_id = :userId AND anime_id = :animeId AND episode_number = :episodeNumber
                """)
                .setParameter("userId", userId)
                .setParameter("animeId", animeId)
                .setParameter("episodeNumber", episodeNumber)
                .getResultList();
        if (rows != null && !rows.isEmpty() && rows.getFirst() instanceof Object[] columns) {
            return new AnimeEpisodeRating(
                    (UUID) columns[0],
                    userId,
                    animeId,
                    episodeNumber,
                    score,
                    toInstant(columns[1]),
                    toInstant(columns[2])
            );
        }
        return new AnimeEpisodeRating(ratingId, userId, animeId, episodeNumber, score, now, now);
    }

    @Override
    @Transactional
    public boolean deleteByUserAndEpisode(UUID userId, UUID animeId, int episodeNumber) {
        int deleted = entityManager.createNativeQuery("""
                DELETE FROM anime_episode_ratings
                WHERE user_id = :userId AND anime_id = :animeId AND episode_number = :episodeNumber
                """)
                .setParameter("userId", userId)
                .setParameter("animeId", animeId)
                .setParameter("episodeNumber", episodeNumber)
                .executeUpdate();
        return deleted > 0;
    }

    @Override
    public Map<Integer, Integer> findUserScoresByAnime(UUID userId, UUID animeId) {
        List<?> rows = entityManager.createNativeQuery("""
                SELECT episode_number, score
                FROM anime_episode_ratings
                WHERE user_id = :userId AND anime_id = :animeId
                ORDER BY episode_number ASC
                """)
                .setParameter("userId", userId)
                .setParameter("animeId", animeId)
                .getResultList();
        Map<Integer, Integer> result = new LinkedHashMap<>();
        if (rows == null) {
            return result;
        }
        for (Object row : rows) {
            if (row instanceof Object[] columns) {
                result.put(
                        ((Number) columns[0]).intValue(),
                        ((Number) columns[1]).intValue()
                );
            }
        }
        return result;
    }

    @Override
    public Optional<Integer> findUserScore(UUID userId, UUID animeId, int episodeNumber) {
        List<?> rows = entityManager.createNativeQuery("""
                SELECT score
                FROM anime_episode_ratings
                WHERE user_id = :userId AND anime_id = :animeId AND episode_number = :episodeNumber
                """)
                .setParameter("userId", userId)
                .setParameter("animeId", animeId)
                .setParameter("episodeNumber", episodeNumber)
                .getResultList();
        if (rows == null || rows.isEmpty() || rows.getFirst() == null) {
            return Optional.empty();
        }
        Object value = rows.getFirst();
        if (value instanceof Number number) {
            return Optional.of(number.intValue());
        }
        return Optional.empty();
    }

    @Override
    public Map<Integer, EpisodeVoteStats> findVoteStatsByAnime(UUID animeId) {
        List<?> rows = entityManager.createNativeQuery("""
                SELECT episode_number, COUNT(*), AVG(score)
                FROM anime_episode_ratings
                WHERE anime_id = :animeId
                GROUP BY episode_number
                ORDER BY episode_number ASC
                """).setParameter("animeId", animeId).getResultList();
        Map<Integer, EpisodeVoteStats> result = new LinkedHashMap<>();
        if (rows == null) {
            return result;
        }
        for (Object row : rows) {
            if (row instanceof Object[] columns) {
                int episodeNumber = ((Number) columns[0]).intValue();
                long count = ((Number) columns[1]).longValue();
                BigDecimal average = toBigDecimal(columns[2]);
                result.put(episodeNumber, new EpisodeVoteStats(count, average));
            }
        }
        return result;
    }

    @Override
    public EpisodeVoteStats findVoteStatsForEpisode(UUID animeId, int episodeNumber) {
        List<?> rows = entityManager.createNativeQuery("""
                SELECT COUNT(*), AVG(score)
                FROM anime_episode_ratings
                WHERE anime_id = :animeId AND episode_number = :episodeNumber
                """)
                .setParameter("animeId", animeId)
                .setParameter("episodeNumber", episodeNumber)
                .getResultList();
        if (rows == null || rows.isEmpty() || !(rows.getFirst() instanceof Object[] columns)) {
            return EpisodeVoteStats.empty();
        }
        long count = ((Number) columns[0]).longValue();
        if (count <= 0) {
            return EpisodeVoteStats.empty();
        }
        return new EpisodeVoteStats(count, toBigDecimal(columns[1]));
    }

    private AnimeEpisode toEpisode(Object[] columns) {
        return new AnimeEpisode(
                (UUID) columns[0],
                (UUID) columns[1],
                ((Number) columns[2]).intValue(),
                (String) columns[3],
                (String) columns[4],
                toLocalDate(columns[5]),
                toBoolean(columns[6]),
                toBoolean(columns[7]),
                toBigDecimal(columns[8]),
                toInstant(columns[9])
        );
    }

    private static Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        return Instant.parse(value.toString());
    }

    private static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        String raw = value.toString();
        return raw.length() >= 10 ? LocalDate.parse(raw.substring(0, 10)) : LocalDate.parse(raw);
    }

    private static boolean toBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        return false;
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        return new BigDecimal(value.toString());
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
