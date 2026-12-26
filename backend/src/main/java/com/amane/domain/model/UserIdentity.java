package com.amane.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * External OIDC identity linked to an Amane user (RN-013, RN-014, ADR-005).
 */
public record UserIdentity(
        UUID id,
        UUID userId,
        String authProvider,
        String externalId,
        Instant linkedAt
) {
    public UserIdentity {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(authProvider, "authProvider must not be null");
        Objects.requireNonNull(externalId, "externalId must not be null");
        Objects.requireNonNull(linkedAt, "linkedAt must not be null");
    }
}
