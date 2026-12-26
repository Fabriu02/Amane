package com.amane.domain.port.out;

import com.amane.domain.model.Recommendation;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for direct anime recommendations and anti-spam quotas (ADR-005, RN-008, RN-033).
 */
public interface RecommendationRepositoryPort {

    Optional<Recommendation> findById(UUID id);

    boolean existsPendingForRecipientAndAnime(UUID recipientId, UUID animeId);

    long countPendingFromSenderToRecipient(UUID senderId, UUID recipientId);

    long countSentSince(UUID senderId, Instant since);

    Recommendation save(Recommendation recommendation);

    void deletePendingBetween(UUID userA, UUID userB);

    RecommendationPage findInbox(
            UUID userId,
            RecommendationDirection direction,
            RecommendationStatus status,
            int page,
            int size
    );

    record RecommendationPage(
            List<Recommendation> content,
            long totalElements,
            int totalPages
    ) {
    }
}
