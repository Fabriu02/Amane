package com.amane.domain.port.in.discovery;

import com.amane.domain.model.Anime;
import com.amane.domain.model.ExplanationLanguage;
import java.util.List;
import java.util.UUID;

/**
 * Generates personalized affinity recommendations or cold-start trending suggestions
 * with bilingual explanations and Micrometer telemetry (F-REC-001, RN-010, RN-036..038, ADR-009).
 */
public interface GetAffinityRecommendationsUseCase {

    default DiscoveryResult getDiscovery(UUID userId, int limit) {
        return getDiscovery(userId, limit, ExplanationLanguage.ES);
    }

    DiscoveryResult getDiscovery(UUID userId, int limit, ExplanationLanguage language);

    record DiscoveryItem(Anime anime, String explanation) {
    }

    record DiscoveryResult(boolean coldStart, List<DiscoveryItem> items) {
    }
}
