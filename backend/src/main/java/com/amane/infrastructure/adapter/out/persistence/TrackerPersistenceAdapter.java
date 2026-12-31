package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.policy.SearchTextNormalizer;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.BayesianMetricsPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeEntryJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeEntryJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * JPA persistence adapter for personal tracker entries (with @Version optimistic locking),
 * Bayesian rewatch metrics aggregation, and social relation lookups (ADR-005).
 */
@Component
public class TrackerPersistenceAdapter implements
        AnimeEntryRepositoryPort,
        SocialRelationLookupPort,
        BayesianMetricsPort {

    private final AnimeEntryJpaRepository entryJpaRepository;
    private final EntityManager entityManager;

    public TrackerPersistenceAdapter(AnimeEntryJpaRepository entryJpaRepository, EntityManager entityManager) {
        this.entryJpaRepository = entryJpaRepository;
        this.entityManager = entityManager;
    }

    @Override
    public boolean existsByUserIdAndAnimeId(UUID userId, UUID animeId) {
        return entryJpaRepository.existsByUserIdAndAnimeId(userId, animeId);
    }

    @Override
    public Optional<AnimeEntry> findByUserIdAndAnimeId(UUID userId, UUID animeId) {
        return entryJpaRepository.findByUserIdAndAnimeId(userId, animeId).map(this::toDomain);
    }

    @Override
    public AnimeEntry save(AnimeEntry entry) {
        AnimeEntryJpaEntity saved = entryJpaRepository.saveAndFlush(toEntity(entry));
        return toDomain(saved);
    }

    @Override
    public void deleteByUserIdAndAnimeId(UUID userId, UUID animeId) {
        entryJpaRepository.deleteByUserIdAndAnimeId(userId, animeId);
    }

    @Override
    public EntryPage findByUserId(UUID userId, WatchStatus status, int page, int size) {
        return findByUserId(userId, status, null, null, page, size);
    }

    @Override
    public EntryPage findByUserId(
            UUID userId,
            WatchStatus status,
            String genre,
            String query,
            int page,
            int size
    ) {
        String rawGenre = (genre == null || genre.isBlank()) ? null : genre.trim();
        String rawQuery = (query == null || query.isBlank()) ? null : query.trim();
        if (rawGenre == null && rawQuery == null) {
            PageRequest pageable = PageRequest.of(page, size);
            Page<AnimeEntryJpaEntity> result = status == null
                    ? entryJpaRepository.findByUserIdOrderByUpdatedAtDesc(userId, pageable)
                    : entryJpaRepository.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, status, pageable);
            List<AnimeEntry> content = result.getContent().stream().map(this::toDomain).toList();
            return new EntryPage(content, result.getTotalElements(), result.getTotalPages());
        }
        return findByUserIdWithFilters(userId, status, rawGenre, rawQuery, page, size);
    }

    @SuppressWarnings("unchecked")
    private EntryPage findByUserIdWithFilters(
            UUID userId,
            WatchStatus status,
            String rawGenre,
            String rawQuery,
            int page,
            int size
    ) {
        List<String> tokens = rawQuery == null ? List.of() : SearchTextNormalizer.tokens(rawQuery);

        StringBuilder where = new StringBuilder("""
                 FROM anime_entries ae
                 JOIN animes a ON a.id = ae.anime_id
                 WHERE ae.user_id = :userId
                """);
        if (status != null) {
            where.append(" AND ae.status = :status ");
        }
        if (rawGenre != null) {
            where.append("""
                     AND EXISTS (
                        SELECT 1 FROM anime_genres ag
                        JOIN genres g ON g.id = ag.genre_id
                        WHERE ag.anime_id = a.id AND LOWER(g.name) = LOWER(:genre)
                    )
                    """);
        }
        if (rawQuery != null) {
            where.append("""
                     AND (
                        a.canonical_title ILIKE :pattern
                        OR BTRIM(LOWER(REGEXP_REPLACE(a.canonical_title, '[^[:alnum:]]+', ' ', 'g'))) LIKE :normalizedPattern
                    """);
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
            if (rawQuery.length() >= 3) {
                where.append(" OR word_similarity(:rawQuery, t.title) > 0.3 ")
                        .append(" OR similarity(t.title, :rawQuery) > 0.2 ");
            }
            where.append(" ) ) ");
            if (!tokens.isEmpty()) {
                where.append(" OR ( ");
                for (int i = 0; i < tokens.size(); i++) {
                    if (i > 0) {
                        where.append(" AND ");
                    }
                    where.append("(BTRIM(LOWER(REGEXP_REPLACE(a.canonical_title, '[^[:alnum:]]+', ' ', 'g'))) LIKE :tok")
                            .append(i)
                            .append(" OR EXISTS (SELECT 1 FROM anime_titles t")
                            .append(i)
                            .append(" WHERE t")
                            .append(i)
                            .append(".anime_id = a.id AND BTRIM(LOWER(REGEXP_REPLACE(t")
                            .append(i)
                            .append(".title, '[^[:alnum:]]+', ' ', 'g'))) LIKE :tok")
                            .append(i)
                            .append("))");
                }
                where.append(" ) ");
            }
            where.append(" ) ");
        }

        Query countQuery = entityManager.createNativeQuery("SELECT COUNT(*) " + where);
        Query idsQuery = entityManager.createNativeQuery(
                "SELECT ae.id " + where + " ORDER BY ae.updated_at DESC LIMIT :limit OFFSET :offset"
        );
        bindEntryFilterParams(countQuery, userId, status, rawGenre, rawQuery, tokens);
        bindEntryFilterParams(idsQuery, userId, status, rawGenre, rawQuery, tokens);
        idsQuery.setParameter("limit", size);
        idsQuery.setParameter("offset", page * size);

        long total = ((Number) countQuery.getSingleResult()).longValue();
        List<?> rawIds = idsQuery.getResultList();
        List<UUID> ids = rawIds == null
                ? List.of()
                : rawIds.stream()
                        .filter(UUID.class::isInstance)
                        .map(UUID.class::cast)
                        .toList();
        Map<UUID, AnimeEntryJpaEntity> byId = entryJpaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(AnimeEntryJpaEntity::getId, Function.identity()));
        List<AnimeEntry> content = ids.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(this::toDomain)
                .toList();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new EntryPage(content, total, totalPages);
    }

    private void bindEntryFilterParams(
            Query target,
            UUID userId,
            WatchStatus status,
            String rawGenre,
            String rawQuery,
            List<String> tokens
    ) {
        target.setParameter("userId", userId);
        if (status != null) {
            target.setParameter("status", status.name());
        }
        if (rawGenre != null) {
            target.setParameter("genre", rawGenre);
        }
        if (rawQuery != null) {
            target.setParameter("pattern", "%" + rawQuery + "%");
            target.setParameter("normalizedPattern", "%" + SearchTextNormalizer.normalize(rawQuery) + "%");
            for (int i = 0; i < tokens.size(); i++) {
                target.setParameter("tok" + i, "%" + tokens.get(i) + "%");
            }
            if (rawQuery.length() >= 3) {
                target.setParameter("rawQuery", rawQuery);
            }
        }
    }

    @Override
    public List<AnimeEntry> findAllByUserId(UUID userId) {
        return entryJpaRepository.findAllByUserId(userId).stream().map(this::toDomain).toList();
    }

    @Override
    public boolean isBlockedInEitherDirection(UUID userA, UUID userB) {
        Number count = (Number) entityManager.createNativeQuery("""
                SELECT COUNT(*) FROM user_blocks
                WHERE (blocker_id = :userA AND blocked_id = :userB)
                   OR (blocker_id = :userB AND blocked_id = :userA)
                """)
                .setParameter("userA", userA)
                .setParameter("userB", userB)
                .getSingleResult();
        return count.longValue() > 0;
    }

    @Override
    public boolean areAcceptedFriends(UUID userA, UUID userB) {
        Number count = (Number) entityManager.createNativeQuery("""
                SELECT COUNT(*) FROM friendships
                WHERE status = 'ACCEPTED'
                  AND ((requester_id = :userA AND addressee_id = :userB)
                    OR (requester_id = :userB AND addressee_id = :userA))
                """)
                .setParameter("userA", userA)
                .setParameter("userB", userB)
                .getSingleResult();
        return count.longValue() > 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<ActiveFriendship> findActiveFriendshipBetween(UUID userA, UUID userB) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT id, requester_id, addressee_id, status
                FROM friendships
                WHERE status IN ('PENDING', 'ACCEPTED')
                  AND ((requester_id = :userA AND addressee_id = :userB)
                    OR (requester_id = :userB AND addressee_id = :userA))
                ORDER BY CASE WHEN status = 'ACCEPTED' THEN 0 ELSE 1 END, created_at DESC
                LIMIT 1
                """)
                .setParameter("userA", userA)
                .setParameter("userB", userB)
                .getResultList();
        if (rows == null || rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = rows.getFirst();
        if (row == null || row.length < 4) {
            return Optional.empty();
        }
        return Optional.of(new ActiveFriendship(
                (UUID) row[0],
                (UUID) row[1],
                (UUID) row[2],
                FriendshipStatus.valueOf((String) row[3])
        ));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<AnimeCommunityAggregate> findAllCommunityAggregates() {
        String sql = """
                SELECT
                    ae.anime_id,
                    COUNT(*) FILTER (WHERE ae.status = 'COMPLETED' OR ae.rewatch_count > 0) AS completed_count,
                    COUNT(*) FILTER (WHERE ae.rewatch_count > 0) AS rewatched_count,
                    COUNT(*) FILTER (WHERE ae.score IS NOT NULL AND u.account_status = 'ACTIVE') AS score_vote_count,
                    COALESCE(SUM(ae.score) FILTER (WHERE ae.score IS NOT NULL AND u.account_status = 'ACTIVE'), 0) AS score_sum
                FROM anime_entries ae
                JOIN users u ON u.id = ae.user_id
                GROUP BY ae.anime_id
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream()
                .map(row -> new AnimeCommunityAggregate(
                        (UUID) row[0],
                        ((Number) row[1]).intValue(),
                        ((Number) row[2]).intValue(),
                        ((Number) row[3]).intValue(),
                        ((Number) row[4]).longValue()
                ))
                .toList();
    }

    @Override
    public void upsertCommunityMetrics(
            UUID animeId,
            int completedCount,
            int rewatchedCount,
            BigDecimal rewatchIndex,
            BigDecimal amaneScore,
            int amaneScoreCount,
            Instant calculatedAt
    ) {
        entityManager.createNativeQuery("""
                INSERT INTO anime_metrics (
                    anime_id, completed_count, rewatched_count, rewatch_index,
                    amane_score, amane_score_count, calculated_at
                )
                VALUES (
                    :animeId, :completedCount, :rewatchedCount, :rewatchIndex,
                    :amaneScore, :amaneScoreCount, :calculatedAt
                )
                ON CONFLICT (anime_id)
                DO UPDATE SET
                    completed_count = EXCLUDED.completed_count,
                    rewatched_count = EXCLUDED.rewatched_count,
                    rewatch_index = EXCLUDED.rewatch_index,
                    amane_score = EXCLUDED.amane_score,
                    amane_score_count = EXCLUDED.amane_score_count,
                    calculated_at = EXCLUDED.calculated_at
                """)
                .setParameter("animeId", animeId)
                .setParameter("completedCount", completedCount)
                .setParameter("rewatchedCount", rewatchedCount)
                .setParameter("rewatchIndex", rewatchIndex)
                .setParameter("amaneScore", amaneScore)
                .setParameter("amaneScoreCount", amaneScoreCount)
                .setParameter("calculatedAt", calculatedAt)
                .executeUpdate();
    }

    private AnimeEntry toDomain(AnimeEntryJpaEntity e) {
        return new AnimeEntry(
                e.getId(),
                e.getUserId(),
                e.getAnimeId(),
                e.getStatus(),
                e.getEpisodesWatched(),
                e.getRewatchCount(),
                e.isRewatchActive(),
                e.getScore() == null ? null : e.getScore().intValue(),
                e.getNotes(),
                e.getVersion(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    private AnimeEntryJpaEntity toEntity(AnimeEntry entry) {
        return new AnimeEntryJpaEntity(
                entry.getId(),
                entry.getUserId(),
                entry.getAnimeId(),
                entry.getStatus(),
                entry.getEpisodesWatched(),
                entry.getRewatchCount(),
                entry.isRewatchActive(),
                entry.getScore() == null ? null : entry.getScore().shortValue(),
                entry.getNotes(),
                entry.getVersion(),
                entry.getCreatedAt(),
                entry.getUpdatedAt()
        );
    }
}
