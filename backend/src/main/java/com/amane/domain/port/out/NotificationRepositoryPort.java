package com.amane.domain.port.out;

import com.amane.domain.model.Notification;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for In-App notifications (ADR-005, F-NTF-001).
 */
public interface NotificationRepositoryPort {

    Notification save(Notification notification);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    long countUnread(UUID userId);

    NotificationPage findByUserId(UUID userId, boolean unreadOnly, int page, int size);

    record NotificationPage(
            List<Notification> content,
            long totalElements,
            int totalPages
    ) {
    }
}
