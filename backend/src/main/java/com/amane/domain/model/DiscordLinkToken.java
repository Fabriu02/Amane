package com.amane.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Ephemeral single-use Discord account link token stored only as a SHA-256 hash (ADR-010, F-BOT-001).
 * Domain-pure model: no framework imports.
 */
public record DiscordLinkToken(
        UUID id,
        UUID userId,
        String tokenHash,
        Instant expiresAt,
        Instant consumedAt,
        Instant createdAt
) {

    public DiscordLinkToken {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(tokenHash, "tokenHash must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /**
     * A token is redeemable when it has not been consumed yet and its expiry instant is strictly in the future.
     */
    public boolean isRedeemableAt(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return consumedAt == null && expiresAt.isAfter(now);
    }

    /**
     * Returns a copy of this token marked as consumed at the supplied instant.
     */
    public DiscordLinkToken markConsumed(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return new DiscordLinkToken(id, userId, tokenHash, expiresAt, now, createdAt);
    }
}
