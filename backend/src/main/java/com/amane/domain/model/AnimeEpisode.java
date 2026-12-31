package com.amane.domain.model;

import com.amane.domain.exception.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain entity for a canonical anime episode (ADR-012 §2.2, F-TRK-008).
 */
public record AnimeEpisode(
        UUID id,
        UUID animeId,
        int episodeNumber,
        String title,
        String romanjiTitle,
        LocalDate airedDate,
        boolean filler,
        boolean recap,
        BigDecimal externalScore,
        Instant syncedAt
) {

    public AnimeEpisode {
        Objects.requireNonNull(animeId, "animeId must not be null");
        if (episodeNumber <= 0) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode number must be greater than or equal to 1."
            );
        }
    }

    /**
     * Determines whether the episode has aired relative to today's UTC date (RN-044).
     */
    public boolean isAired(AiringStatus animeAiringStatus, LocalDate todayUtc) {
        if (animeAiringStatus == AiringStatus.NOT_YET_AIRED) {
            return false;
        }
        if (airedDate != null && todayUtc != null && airedDate.isAfter(todayUtc)) {
            return false;
        }
        return true;
    }
}
