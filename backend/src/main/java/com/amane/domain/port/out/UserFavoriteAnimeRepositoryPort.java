package com.amane.domain.port.out;

import com.amane.domain.model.Anime;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port for the curated profile favorites showcase (F-PRF-002, RN-046, ADR-013).
 */
public interface UserFavoriteAnimeRepositoryPort {

    /**
     * Returns hydrated favorites ordered by display_order ASC (1..N).
     */
    List<Anime> findFavoriteAnimesByUserId(UUID userId);

    List<UUID> findFavoriteAnimeIdsByUserId(UUID userId);

    /**
     * Atomically replaces the user's favorites with the provided ordered list (1..N).
     */
    void replaceFavorites(UUID userId, List<UUID> orderedAnimeIds, Instant addedAt);
}
