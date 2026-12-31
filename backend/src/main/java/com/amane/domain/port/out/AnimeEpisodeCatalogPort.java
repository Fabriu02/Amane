package com.amane.domain.port.out;

import com.amane.domain.model.ExternalEpisodeData;
import java.util.List;

/**
 * Outbound port for external episode metadata resolution (ADR-012 §2.1).
 */
public interface AnimeEpisodeCatalogPort {

    EpisodeFetchResult fetchEpisodesByMalId(String malId);

    record EpisodeFetchResult(List<ExternalEpisodeData> episodes, boolean degraded) {
        public EpisodeFetchResult {
            episodes = episodes == null ? List.of() : List.copyOf(episodes);
        }
    }
}
