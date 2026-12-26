package com.amane.infrastructure.adapter.out.persistence.entity;

import com.amane.domain.model.RecommendationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "recommendations")
public class RecommendationJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "sender_id")
    private UUID senderId;

    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    @Column(name = "anime_id", nullable = false, updatable = false)
    private UUID animeId;

    @Column(name = "reason", nullable = false, length = 280)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RecommendationStatus status;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected RecommendationJpaEntity() {
    }

    public RecommendationJpaEntity(
            UUID id,
            UUID senderId,
            UUID recipientId,
            UUID animeId,
            String reason,
            RecommendationStatus status,
            Instant sentAt,
            Instant resolvedAt
    ) {
        this.id = id;
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.animeId = animeId;
        this.reason = reason;
        this.status = status;
        this.sentAt = sentAt;
        this.resolvedAt = resolvedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSenderId() {
        return senderId;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public UUID getAnimeId() {
        return animeId;
    }

    public String getReason() {
        return reason;
    }

    public RecommendationStatus getStatus() {
        return status;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
