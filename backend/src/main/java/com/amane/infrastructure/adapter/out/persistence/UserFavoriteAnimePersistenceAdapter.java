package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.Anime;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.UserFavoriteAnimeRepositoryPort;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA persistence adapter for the curated favorites showcase normalized in 3FN
 * (F-PRF-002, RN-046, ADR-013, ADR-005).
 */
@Component
public class UserFavoriteAnimePersistenceAdapter implements UserFavoriteAnimeRepositoryPort {

    private final EntityManager entityManager;
    private final AnimeRepositoryPort animeRepositoryPort;

    public UserFavoriteAnimePersistenceAdapter(
            EntityManager entityManager,
            AnimeRepositoryPort animeRepositoryPort
    ) {
        this.entityManager = entityManager;
        this.animeRepositoryPort = animeRepositoryPort;
    }

    @Override
    public List<Anime> findFavoriteAnimesByUserId(UUID userId) {
        List<UUID> orderedIds = findFavoriteAnimeIdsByUserId(userId);
        if (orderedIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, Anime> hydrated = animeRepositoryPort.findByIds(orderedIds);
        if (hydrated == null || hydrated.isEmpty()) {
            return List.of();
        }
        List<Anime> ordered = new ArrayList<>(orderedIds.size());
        for (UUID animeId : orderedIds) {
            Anime anime = hydrated.get(animeId);
            if (anime != null) {
                ordered.add(anime);
            }
        }
        return List.copyOf(ordered);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<UUID> findFavoriteAnimeIdsByUserId(UUID userId) {
        List<?> rows = entityManager.createNativeQuery("""
                SELECT anime_id
                FROM user_favorite_animes
                WHERE user_id = :userId
                ORDER BY display_order ASC
                """)
                .setParameter("userId", userId)
                .getResultList();
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows.stream()
                .filter(UUID.class::isInstance)
                .map(UUID.class::cast)
                .toList();
    }

    @Override
    @Transactional
    public void replaceFavorites(UUID userId, List<UUID> orderedAnimeIds, Instant addedAt) {
        entityManager.createNativeQuery("DELETE FROM user_favorite_animes WHERE user_id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
        if (orderedAnimeIds == null || orderedAnimeIds.isEmpty()) {
            return;
        }
        int displayOrder = 1;
        for (UUID animeId : orderedAnimeIds) {
            entityManager.createNativeQuery("""
                    INSERT INTO user_favorite_animes (user_id, anime_id, display_order, added_at)
                    VALUES (:userId, :animeId, :displayOrder, :addedAt)
                    """)
                    .setParameter("userId", userId)
                    .setParameter("animeId", animeId)
                    .setParameter("displayOrder", (short) displayOrder)
                    .setParameter("addedAt", addedAt)
                    .executeUpdate();
            displayOrder++;
        }
    }
}
