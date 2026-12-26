package com.amane.domain.port.in.notification;

import com.amane.domain.model.Notification;
import com.amane.domain.model.NotificationPreferences;
import java.util.List;
import java.util.UUID;

/**
 * Manages In-App notifications and opt-in email notification preferences (F-NTF-001..002, RN-017..018).
 */
public interface ManageNotificationUseCase {

    NotificationPageResult listNotifications(UUID userId, boolean unreadOnly, int page, int size);

    void markAsRead(UUID userId, UUID notificationId);

    NotificationPreferences getPreferences(UUID userId);

    NotificationPreferences updatePreferences(
            UUID userId,
            boolean emailRecommendations,
            boolean emailFriendRequests,
            boolean emailSequels
    );

    record NotificationPageResult(
            List<Notification> content,
            long unreadCount,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
