package com.amane.domain.port.out;

import com.amane.domain.model.AnimeEpisode;
import com.amane.domain.model.ExternalEpisodeData;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for persistent canonical episode metadata (ADR-012 §2.2).
 */
public interface AnimeEpisodeRepositoryPort {

    Optional<Instant> findEpisodesSyncedAt(UUID animeId);

    void updateEpisodesSyncedAt(UUID animeId, Instant syncedAt);

    List<AnimeEpisode> findAllByAnimeIdOrderByNumber(UUID animeId);

    Optional<AnimeEpisode> findByAnimeIdAndNumber(UUID animeId, int episodeNumber);

    /**
     * Upserts metadata for the provided episodes without deleting existing rows, so that
     * ratings referencing (anime_id, episode_number) with ON DELETE CASCADE are preserved.
     */
    List<AnimeEpisode> upsertEpisodes(UUID animeId, List<ExternalEpisodeData> episodes, Instant syncedAt);
}
