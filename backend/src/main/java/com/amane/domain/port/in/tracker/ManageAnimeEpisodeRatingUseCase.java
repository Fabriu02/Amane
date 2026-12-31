package com.amane.domain.port.in.tracker;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Use case for creating, updating and deleting a user's episode rating (F-TRK-009, RN-004, RN-044..045).
 */
public interface ManageAnimeEpisodeRatingUseCase {

    AnimeEpisodeView rateEpisode(UUID userId, UUID animeId, int episodeNumber, int score);

    AnimeEpisodeView deleteEpisodeRating(UUID userId, UUID animeId, int episodeNumber);

    record AnimeEpisodeView(
            int episodeNumber,
            String title,
            String romanjiTitle,
            LocalDate airedDate,
            boolean aired,
            boolean filler,
            boolean recap,
            BigDecimal communityScore,
            long voteCount,
            String confidenceLabel,
            BigDecimal externalScore,
            Integer userScore
    ) {
    }
}
