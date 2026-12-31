package com.amane.domain.model;

import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain entity for an individual user's episode rating on a 1..10 scale (RN-004, ADR-012 §2.2).
 */
public record AnimeEpisodeRating(
        UUID id,
        UUID userId,
        UUID animeId,
        int episodeNumber,
        int score,
        Instant createdAt,
        Instant updatedAt
) {

    public AnimeEpisodeRating {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(animeId, "animeId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        if (episodeNumber <= 0) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode number must be greater than or equal to 1."
            );
        }
        if (score < 1 || score > 10) {
            throw new DomainRuleViolationException(
                    "INVALID_EPISODE_SCORE",
                    "Episode score must be between 1 and 10 (RN-004)."
            );
        }
    }

    public AnimeEpisodeRating withScore(int newScore, Instant now) {
        return new AnimeEpisodeRating(id, userId, animeId, episodeNumber, newScore, createdAt, now);
    }
}
