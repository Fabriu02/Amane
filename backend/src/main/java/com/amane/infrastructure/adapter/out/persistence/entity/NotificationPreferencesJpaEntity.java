package com.amane.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreferencesJpaEntity {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "email_recommendations", nullable = false)
    private boolean emailRecommendations;

    @Column(name = "email_friend_requests", nullable = false)
    private boolean emailFriendRequests;

    @Column(name = "email_sequels", nullable = false)
    private boolean emailSequels;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreferencesJpaEntity() {
    }

    public NotificationPreferencesJpaEntity(
            UUID userId,
            boolean emailRecommendations,
            boolean emailFriendRequests,
            boolean emailSequels,
            Instant updatedAt
    ) {
        this.userId = userId;
        this.emailRecommendations = emailRecommendations;
        this.emailFriendRequests = emailFriendRequests;
        this.emailSequels = emailSequels;
        this.updatedAt = updatedAt;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isEmailRecommendations() {
        return emailRecommendations;
    }

    public boolean isEmailFriendRequests() {
        return emailFriendRequests;
    }

    public boolean isEmailSequels() {
        return emailSequels;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
