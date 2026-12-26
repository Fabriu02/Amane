package com.amane.domain.model;

import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Unilateral silent user block record (F-SOC-006, RN-031).
 */
public record UserBlock(
        UUID id,
        UUID blockerId,
        UUID blockedId,
        Instant createdAt
) {
    public UserBlock {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(blockerId, "blockerId must not be null");
        Objects.requireNonNull(blockedId, "blockedId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        if (blockerId.equals(blockedId)) {
            throw new DomainRuleViolationException("SELF_BLOCK_NOT_ALLOWED", "Cannot block yourself.");
        }
    }
}
