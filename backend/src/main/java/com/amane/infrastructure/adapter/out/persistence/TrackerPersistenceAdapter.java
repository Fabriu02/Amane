package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.BayesianMetricsPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeEntryJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeEntryJpaRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
        PageRequest pageable = PageRequest.of(page, size);
        Page<AnimeEntryJpaEntity> result = status == null
                ? entryJpaRepository.findByUserIdOrderByUpdatedAtDesc(userId, pageable)
                : entryJpaRepository.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, status, pageable);
        List<AnimeEntry> content = result.getContent().stream().map(this::toDomain).toList();
        return new EntryPage(content, result.getTotalElements(), result.getTotalPages());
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
    public List<AnimeRewatchAggregate> findAllRewatchAggregates() {
        String sql = """
                SELECT
                    anime_id,
                    COUNT(*) FILTER (WHERE status = 'COMPLETED' OR rewatch_count > 0) AS completed_count,
                    COUNT(*) FILTER (WHERE rewatch_count > 0) AS rewatched_count
                FROM anime_entries
                GROUP BY anime_id
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream()
                .map(row -> new AnimeRewatchAggregate(
                        (UUID) row[0],
                        ((Number) row[1]).intValue(),
                        ((Number) row[2]).intValue()
                ))
                .toList();
    }

    @Override
    public void upsertRewatchMetric(
            UUID animeId,
            int completedCount,
            int rewatchedCount,
            BigDecimal rewatchIndex,
            Instant calculatedAt
    ) {
        entityManager.createNativeQuery("""
                INSERT INTO anime_metrics (anime_id, completed_count, rewatched_count, rewatch_index, calculated_at)
                VALUES (:animeId, :completedCount, :rewatchedCount, :rewatchIndex, :calculatedAt)
                ON CONFLICT (anime_id)
                DO UPDATE SET
                    completed_count = EXCLUDED.completed_count,
                    rewatched_count = EXCLUDED.rewatched_count,
                    rewatch_index = EXCLUDED.rewatch_index,
                    calculated_at = EXCLUDED.calculated_at
                """)
                .setParameter("animeId", animeId)
                .setParameter("completedCount", completedCount)
                .setParameter("rewatchedCount", rewatchedCount)
                .setParameter("rewatchIndex", rewatchIndex)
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
