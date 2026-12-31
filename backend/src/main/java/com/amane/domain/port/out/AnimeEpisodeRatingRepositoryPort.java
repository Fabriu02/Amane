package com.amane.domain.port.out;

import com.amane.domain.model.AnimeEpisodeRating;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for per-episode community ratings and instant aggregation (ADR-012 §2.2..2.3).
 */
public interface AnimeEpisodeRatingRepositoryPort {

    AnimeEpisodeRating saveOrUpdate(UUID userId, UUID animeId, int episodeNumber, int score, Instant now);

    boolean deleteByUserAndEpisode(UUID userId, UUID animeId, int episodeNumber);

    Map<Integer, Integer> findUserScoresByAnime(UUID userId, UUID animeId);

    Optional<Integer> findUserScore(UUID userId, UUID animeId, int episodeNumber);

    Map<Integer, EpisodeVoteStats> findVoteStatsByAnime(UUID animeId);

    EpisodeVoteStats findVoteStatsForEpisode(UUID animeId, int episodeNumber);

    record EpisodeVoteStats(long voteCount, BigDecimal averageScore) {
        public static EpisodeVoteStats empty() {
            return new EpisodeVoteStats(0, null);
        }
    }
}
