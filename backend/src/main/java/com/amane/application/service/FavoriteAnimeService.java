package com.amane.application.service;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.Anime;
import com.amane.domain.port.in.tracker.ManageFavoriteAnimesUseCase;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.UserFavoriteAnimeRepositoryPort;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service managing the curated favorites showcase (0..5 unique ordered animes)
 * (F-PRF-002, RN-046, ADR-013).
 */
@Service
public class FavoriteAnimeService implements ManageFavoriteAnimesUseCase {

    public static final int MAX_FAVORITES = 5;

    private final UserFavoriteAnimeRepositoryPort favoriteAnimeRepositoryPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final ClockPort clockPort;

    public FavoriteAnimeService(
            UserFavoriteAnimeRepositoryPort favoriteAnimeRepositoryPort,
            AnimeRepositoryPort animeRepositoryPort,
            ClockPort clockPort
    ) {
        this.favoriteAnimeRepositoryPort = favoriteAnimeRepositoryPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.clockPort = clockPort;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Anime> getMyFavorites(UUID userId) {
        return favoriteAnimeRepositoryPort.findFavoriteAnimesByUserId(userId);
    }

    @Override
    @Transactional
    public List<Anime> updateMyFavorites(UUID userId, List<UUID> orderedAnimeIds) {
        if (orderedAnimeIds == null) {
            throw new DomainRuleViolationException(
                    "INVALID_FAVORITE_LIST",
                    "animeIds must not be null (RN-046)."
            );
        }
        if (orderedAnimeIds.size() > MAX_FAVORITES) {
            throw new DomainRuleViolationException(
                    "FAVORITES_LIMIT_EXCEEDED",
                    "You can select at most " + MAX_FAVORITES + " favorite animes (RN-046)."
            );
        }

        Set<UUID> seen = new HashSet<>();
        for (UUID animeId : orderedAnimeIds) {
            if (animeId == null) {
                throw new DomainRuleViolationException(
                        "DUPLICATE_FAVORITE_ANIME",
                        "Favorites list cannot contain null entries (RN-046)."
                );
            }
            if (!seen.add(animeId)) {
                throw new DomainRuleViolationException(
                        "DUPLICATE_FAVORITE_ANIME",
                        "Favorites list cannot contain duplicate animes (RN-046)."
                );
            }
        }

        List<UUID> requested = List.copyOf(orderedAnimeIds);
        if (requested.isEmpty()) {
            favoriteAnimeRepositoryPort.replaceFavorites(userId, List.of(), clockPort.nowUtc());
            return List.of();
        }

        Map<UUID, Anime> hydrated = animeRepositoryPort.findByIds(requested);
        List<Anime> resolved = new ArrayList<>(requested.size());
        for (UUID animeId : requested) {
            Anime anime = hydrated == null ? null : hydrated.get(animeId);
            if (anime == null) {
                throw new ResourceNotFoundException(
                        "ANIME_NOT_FOUND",
                        "Anime not found: " + animeId
                );
            }
            resolved.add(anime);
        }

        favoriteAnimeRepositoryPort.replaceFavorites(userId, requested, clockPort.nowUtc());
        return List.copyOf(resolved);
    }
}
