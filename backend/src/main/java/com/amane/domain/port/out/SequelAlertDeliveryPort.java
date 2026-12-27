package com.amane.domain.port.out;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.SequelAlertStage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port for scanning unnotified sequel announcements/airings and recording
 * idempotent deliveries in sequel_alert_deliveries (ADR-009, F-NOT-001, RN-017, RN-043).
 */
public interface SequelAlertDeliveryPort {

    List<UndeliveredSequelAlert> findUndeliveredAlerts(int limit);

    /**
     * Atomically records delivery (ON CONFLICT DO NOTHING). Returns true only if inserted for the first time.
     */
    boolean markAlertDelivered(UUID userId, UUID sequelAnimeId, SequelAlertStage stage, Instant notifiedAt);

    record UndeliveredSequelAlert(
            UUID followerUserId,
            UUID followedAnimeId,
            String followedTitle,
            UUID sequelAnimeId,
            String sequelTitle,
            AiringStatus sequelAiringStatus,
            SequelAlertStage stage
    ) {
    }
}
