package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.Anime;
import com.amane.domain.model.RelationType;
import com.amane.domain.policy.AffinityScoringEngine.RatedAnime;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort;
import jakarta.persistence.EntityManager;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * PostgreSQL read adapter for Discovery affinity vectors and multiformat sequel feeds (F-REC-001, F-NOT-001).
 */
@Component
public class DiscoveryAndSequelPersistenceAdapter implements DiscoveryAndSequelQueryPort {

    private final EntityManager entityManager;
    private final AnimeRepositoryPort animeRepositoryPort;

    public DiscoveryAndSequelPersistenceAdapter(
            EntityManager entityManager,
            AnimeRepositoryPort animeRepositoryPort
    ) {
        this.entityManager = entityManager;
        this.animeRepositoryPort = animeRepositoryPort;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Set<UUID> findAllTrackedAnimeIds(UUID userId) {
        List<UUID> ids = entityManager.createNativeQuery(
                "SELECT anime_id FROM anime_entries WHERE user_id = :userId"
        ).setParameter("userId", userId).getResultList();
        return new HashSet<>(ids);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<RatedAnime> findRatedAnimesByUserId(UUID userId) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT anime_id, score
                FROM anime_entries
                WHERE user_id = :userId AND score IS NOT NULL
                """).setParameter("userId", userId).getResultList();

        return rows.stream()
                .map(row -> {
                    UUID animeId = (UUID) row[0];
                    Integer score = ((Number) row[1]).intValue();
                    return animeRepositoryPort.findById(animeId)
                            .map(anime -> new RatedAnime(anime, score))
                            .orElse(null);
                })
                .filter(r -> r != null)
                .toList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Anime> findCandidateAnimesNotInUserList(UUID userId, int maxCandidates) {
        List<UUID> ids = entityManager.createNativeQuery("""
                SELECT a.id
                FROM animes a
                WHERE NOT EXISTS (
                    SELECT 1 FROM anime_entries ae
                    WHERE ae.user_id = :userId AND ae.anime_id = a.id
                )
                ORDER BY a.global_score DESC NULLS LAST, a.canonical_title ASC
                LIMIT :limit
                """)
                .setParameter("userId", userId)
                .setParameter("limit", maxCandidates)
                .getResultList();

        return ids.stream()
                .map(animeRepositoryPort::findById)
                .flatMap(Optional::stream)
                .toList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public SequelRelationsPage findSequelRelationsForUser(UUID userId, int page, int size) {
        long total = ((Number) entityManager.createNativeQuery("""
                SELECT COUNT(*)
                FROM anime_relations ar
                JOIN anime_entries ae ON ae.anime_id = ar.source_anime_id
                WHERE ae.user_id = :userId
                  AND ar.relation_type IN ('SEQUEL', 'SPIN_OFF', 'SIDE_STORY')
                """).setParameter("userId", userId).getSingleResult()).longValue();

        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT ar.source_anime_id, ar.target_anime_id, ar.relation_type
                FROM anime_relations ar
                JOIN anime_entries ae ON ae.anime_id = ar.source_anime_id
                JOIN animes target ON target.id = ar.target_anime_id
                WHERE ae.user_id = :userId
                  AND ar.relation_type IN ('SEQUEL', 'SPIN_OFF', 'SIDE_STORY')
                ORDER BY target.start_date DESC NULLS LAST, target.canonical_title ASC
                LIMIT :limit OFFSET :offset
                """)
                .setParameter("userId", userId)
                .setParameter("limit", size)
                .setParameter("offset", page * size)
                .getResultList();

        List<SequelRelationRow> content = rows.stream()
                .map(r -> new SequelRelationRow(
                        (UUID) r[0],
                        (UUID) r[1],
                        RelationType.valueOf((String) r[2])
                ))
                .toList();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new SequelRelationsPage(content, total, totalPages);
    }
}
