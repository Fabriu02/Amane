package com.amane.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * In-App notification entity (F-NTF-001, RN-017).
 */
public class Notification {

    private final UUID id;
    private final UUID userId;
    private final NotificationType type;
    private final String title;
    private final String message;
    private final String actionUrl;
    private boolean read;
    private final Instant createdAt;

    public Notification(
            UUID id,
            UUID userId,
            NotificationType type,
            String title,
            String message,
            String actionUrl,
            boolean read,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.title = Objects.requireNonNull(title, "title must not be null");
        this.message = Objects.requireNonNull(message, "message must not be null");
        this.actionUrl = Objects.requireNonNull(actionUrl, "actionUrl must not be null");
        this.read = read;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public static Notification createUnread(
            UUID id,
            UUID userId,
            NotificationType type,
            String title,
            String message,
            String actionUrl,
            Instant now
    ) {
        return new Notification(id, userId, type, title, message, actionUrl, false, now);
    }

    public void markAsRead() {
        this.read = true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public String getActionUrl() {
        return actionUrl;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
