package com.amane.domain.port.in.social;

import com.amane.domain.model.Anime;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.WatchStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Sends, queries, accepts, and dismisses direct anime recommendations (F-SOC-002..003, RN-005..009, RN-033).
 */
public interface ManageRecommendationUseCase {

    RecommendationView sendRecommendation(UUID senderId, SendRecommendationCommand command);

    RecommendationView acceptRecommendation(UUID recipientId, UUID recommendationId, WatchStatus targetStatus);

    void dismissRecommendation(UUID recipientId, UUID recommendationId);

    RecommendationPageResult getInbox(
            UUID userId,
            RecommendationDirection direction,
            RecommendationStatus status,
            int page,
            int size
    );

    record SendRecommendationCommand(
            String recipientUsername,
            UUID animeId,
            String reason,
            boolean confirmIfDropped
    ) {
    }

    record RecommendationView(
            UUID id,
            String senderUsername,
            String recipientUsername,
            Anime anime,
            String reason,
            RecommendationStatus status,
            Instant sentAt
    ) {
    }

    record RecommendationPageResult(
            List<RecommendationView> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
