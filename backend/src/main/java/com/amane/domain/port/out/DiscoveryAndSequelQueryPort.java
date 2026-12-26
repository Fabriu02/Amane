package com.amane.domain.port.out;

import com.amane.domain.model.Anime;
import com.amane.domain.model.RelationType;
import com.amane.domain.policy.AffinityScoringEngine.RatedAnime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Read port supplying rated entries, unseen candidates, and multiformat sequel relations for Discovery and News.
 */
public interface DiscoveryAndSequelQueryPort {

    Set<UUID> findAllTrackedAnimeIds(UUID userId);

    List<RatedAnime> findRatedAnimesByUserId(UUID userId);

    List<Anime> findCandidateAnimesNotInUserList(UUID userId, int maxCandidates);

    SequelRelationsPage findSequelRelationsForUser(UUID userId, int page, int size);

    record SequelRelationRow(UUID followedAnimeId, UUID sequelAnimeId, RelationType relationType) {
    }

    record SequelRelationsPage(
            List<SequelRelationRow> content,
            long totalElements,
            int totalPages
    ) {
    }
}
