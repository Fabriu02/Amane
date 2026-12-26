package com.amane.application.event;

import com.amane.domain.model.NotificationType;
import java.util.UUID;

/**
 * Domain event published inside a transaction and consumed AFTER_COMMIT asynchronously
 * for opt-in email dispatch (RN-018, RN-019, architect.md §6.4).
 */
public record NotificationCreatedEvent(
        UUID recipientUserId,
        NotificationType type,
        String title,
        String message,
        String actionUrl
) {
}
