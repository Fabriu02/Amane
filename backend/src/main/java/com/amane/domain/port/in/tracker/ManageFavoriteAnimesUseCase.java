package com.amane.domain.port.in.tracker;

import com.amane.domain.model.Anime;
import java.util.List;
import java.util.UUID;

/**
 * Inbound port for reading and updating the authenticated user's favorites showcase
 * (F-PRF-002, RN-046, ADR-013).
 */
public interface ManageFavoriteAnimesUseCase {

    List<Anime> getMyFavorites(UUID userId);

    List<Anime> updateMyFavorites(UUID userId, List<UUID> orderedAnimeIds);
}
