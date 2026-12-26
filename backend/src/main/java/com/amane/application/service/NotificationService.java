package com.amane.application.service;

import com.amane.application.event.NotificationCreatedEvent;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.Notification;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.NotificationType;
import com.amane.domain.port.in.notification.ManageNotificationUseCase;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.NotificationPreferencesRepositoryPort;
import com.amane.domain.port.out.NotificationRepositoryPort;
import com.amane.domain.port.out.NotificationRepositoryPort.NotificationPage;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages In-App notifications, opt-in email preferences, and AFTER_COMMIT event dispatch (F-NTF-001..002, RN-017..019).
 */
@Service
public class NotificationService implements ManageNotificationUseCase {

    private final NotificationRepositoryPort notificationRepositoryPort;
    private final NotificationPreferencesRepositoryPort preferencesRepositoryPort;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationService(
            NotificationRepositoryPort notificationRepositoryPort,
            NotificationPreferencesRepositoryPort preferencesRepositoryPort,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.notificationRepositoryPort = notificationRepositoryPort;
        this.preferencesRepositoryPort = preferencesRepositoryPort;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Persists an In-App notification (RN-017) and publishes an AFTER_COMMIT event for optional async email (RN-018..019).
     */
    @Transactional
    public Notification notifyUser(
            UUID recipientUserId,
            NotificationType type,
            String title,
            String message,
            String actionUrl
    ) {
        Notification notification = Notification.createUnread(
                idGeneratorPort.nextId(),
                recipientUserId,
                type,
                title,
                message,
                actionUrl,
                clockPort.nowUtc()
        );
        Notification saved = notificationRepositoryPort.save(notification);
        eventPublisher.publishEvent(new NotificationCreatedEvent(recipientUserId, type, title, message, actionUrl));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPageResult listNotifications(UUID userId, boolean unreadOnly, int page, int size) {
        NotificationPage result = notificationRepositoryPort.findByUserId(userId, unreadOnly, page, size);
        long unreadCount = notificationRepositoryPort.countUnread(userId);
        return new NotificationPageResult(
                result.content(),
                unreadCount,
                page,
                size,
                result.totalElements(),
                result.totalPages()
        );
    }

    @Override
    @Transactional
    public void markAsRead(UUID userId, UUID notificationId) {
        Notification notification = notificationRepositoryPort.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "NOTIFICATION_NOT_FOUND",
                        "Notification not found: " + notificationId
                ));
        if (!notification.isRead()) {
            notification.markAsRead();
            notificationRepositoryPort.save(notification);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPreferences getPreferences(UUID userId) {
        return preferencesRepositoryPort.findByUserId(userId)
                .orElseGet(() -> NotificationPreferences.defaultOptOut(userId, clockPort.nowUtc()));
    }

    @Override
    @Transactional
    public NotificationPreferences updatePreferences(
            UUID userId,
            boolean emailRecommendations,
            boolean emailFriendRequests,
            boolean emailSequels
    ) {
        NotificationPreferences updated = new NotificationPreferences(
                userId,
                emailRecommendations,
                emailFriendRequests,
                emailSequels,
                clockPort.nowUtc()
        );
        return preferencesRepositoryPort.save(updated);
    }
}
