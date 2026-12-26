package com.amane.domain.model;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Direct anime recommendation from one friend to another (F-SOC-002..003, RN-005..009, RN-022).
 */
public class Recommendation {

    public static final int MIN_REASON_LENGTH = 10;
    public static final int MAX_REASON_LENGTH = 280;

    private final UUID id;
    private final UUID senderId; // nullable when sender purged under GDPR (RN-022)
    private final UUID recipientId;
    private final UUID animeId;
    private final String reason;
    private RecommendationStatus status;
    private final Instant sentAt;
    private Instant resolvedAt;

    public Recommendation(
            UUID id,
            UUID senderId,
            UUID recipientId,
            UUID animeId,
            String reason,
            RecommendationStatus status,
            Instant sentAt,
            Instant resolvedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.senderId = senderId;
        this.recipientId = Objects.requireNonNull(recipientId, "recipientId must not be null");
        if (senderId != null && senderId.equals(recipientId)) {
            throw new DomainRuleViolationException("SELF_RECOMMENDATION_NOT_ALLOWED", "You cannot recommend an anime to yourself (RN-006).");
        }
        this.animeId = Objects.requireNonNull(animeId, "animeId must not be null");
        if (reason == null || reason.trim().length() < MIN_REASON_LENGTH || reason.trim().length() > MAX_REASON_LENGTH) {
            throw new DomainRuleViolationException(
                    "INVALID_RECOMMENDATION_REASON",
                    "Recommendation reason must be between 10 and 280 characters."
            );
        }
        this.reason = reason.trim();
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.sentAt = Objects.requireNonNull(sentAt, "sentAt must not be null");
        this.resolvedAt = resolvedAt;
    }

    public static Recommendation createPending(
            UUID id,
            UUID senderId,
            UUID recipientId,
            UUID animeId,
            String reason,
            Instant now
    ) {
        Objects.requireNonNull(senderId, "senderId must not be null");
        return new Recommendation(id, senderId, recipientId, animeId, reason, RecommendationStatus.PENDING, now, null);
    }

    public void accept(UUID actorUserId, Instant now) {
        ensureRecipientPending(actorUserId);
        this.status = RecommendationStatus.ACCEPTED;
        this.resolvedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void dismiss(UUID actorUserId, Instant now) {
        ensureRecipientPending(actorUserId);
        this.status = RecommendationStatus.DISMISSED;
        this.resolvedAt = Objects.requireNonNull(now, "now must not be null");
    }

    private void ensureRecipientPending(UUID actorUserId) {
        if (!recipientId.equals(actorUserId)) {
            throw new AccessDeniedDomainException("NOT_RECOMMENDATION_RECIPIENT", "Only the recipient can resolve this recommendation.");
        }
        if (status != RecommendationStatus.PENDING) {
            throw new DomainRuleViolationException("RECOMMENDATION_NOT_PENDING", "Recommendation is not in PENDING state.");
        }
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
