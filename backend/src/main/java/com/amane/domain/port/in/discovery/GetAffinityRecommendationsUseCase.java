package com.amane.domain.port.in.discovery;

import com.amane.domain.model.Anime;
import java.util.List;
import java.util.UUID;

/**
 * Generates personalized affinity recommendations or cold-start trending suggestions (F-REC-001, RN-010, RN-036..038).
 */
public interface GetAffinityRecommendationsUseCase {

    DiscoveryResult getDiscovery(UUID userId, int limit);

    record DiscoveryItem(Anime anime, String explanation) {
    }

    record DiscoveryResult(boolean coldStart, List<DiscoveryItem> items) {
    }
}
