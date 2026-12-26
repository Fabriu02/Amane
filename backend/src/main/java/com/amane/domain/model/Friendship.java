package com.amane.domain.model;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain aggregate representing a bilateral friendship or friend request (F-SOC-001, F-SOC-004..005, RN-029..030).
 */
public class Friendship {

    private final UUID id;
    private final UUID requesterId;
    private final UUID addresseeId;
    private FriendshipStatus status;
    private final Instant createdAt;
    private Instant resolvedAt;

    public Friendship(
            UUID id,
            UUID requesterId,
            UUID addresseeId,
            FriendshipStatus status,
            Instant createdAt,
            Instant resolvedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.requesterId = Objects.requireNonNull(requesterId, "requesterId must not be null");
        this.addresseeId = Objects.requireNonNull(addresseeId, "addresseeId must not be null");
        if (requesterId.equals(addresseeId)) {
            throw new DomainRuleViolationException("SELF_FRIENDSHIP_NOT_ALLOWED", "Cannot send a friend request to yourself.");
        }
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.resolvedAt = resolvedAt;
    }

    public static Friendship createPending(UUID id, UUID requesterId, UUID addresseeId, Instant now) {
        return new Friendship(id, requesterId, addresseeId, FriendshipStatus.PENDING, now, null);
    }

    public void accept(UUID actorUserId, Instant now) {
        if (!addresseeId.equals(actorUserId)) {
            throw new AccessDeniedDomainException("NOT_REQUEST_ADDRESSEE", "Only the recipient can accept a friend request.");
        }
        if (status != FriendshipStatus.PENDING) {
            throw new DomainRuleViolationException("FRIENDSHIP_NOT_PENDING", "Friend request is not in PENDING state.");
        }
        this.status = FriendshipStatus.ACCEPTED;
        this.resolvedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void reject(UUID actorUserId, Instant now) {
        if (!addresseeId.equals(actorUserId)) {
            throw new AccessDeniedDomainException("NOT_REQUEST_ADDRESSEE", "Only the recipient can reject a friend request.");
        }
        if (status != FriendshipStatus.PENDING) {
            throw new DomainRuleViolationException("FRIENDSHIP_NOT_PENDING", "Friend request is not in PENDING state.");
        }
        this.status = FriendshipStatus.REJECTED;
        this.resolvedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void cancelPending(UUID actorUserId, Instant now) {
        if (!requesterId.equals(actorUserId)) {
            throw new AccessDeniedDomainException("NOT_REQUEST_SENDER", "Only the sender can cancel a pending friend request.");
        }
        if (status != FriendshipStatus.PENDING) {
            throw new DomainRuleViolationException("FRIENDSHIP_NOT_PENDING", "Friend request is not in PENDING state.");
        }
        this.status = FriendshipStatus.CANCELLED;
        this.resolvedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public boolean involves(UUID userId) {
        return requesterId.equals(userId) || addresseeId.equals(userId);
    }

    public UUID otherUserId(UUID userId) {
        return requesterId.equals(userId) ? addresseeId : requesterId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRequesterId() {
        return requesterId;
    }

    public UUID getAddresseeId() {
        return addresseeId;
    }

    public FriendshipStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
