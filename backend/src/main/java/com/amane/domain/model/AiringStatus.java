package com.amane.domain.model;

import java.time.Duration;

/**
 * Canonical broadcast status with L2 PostgreSQL sync freshness TTLs (RN-039..040, ADR-003).
 */
public enum AiringStatus {
    AIRING(Duration.ofHours(6)),
    NOT_YET_AIRED(Duration.ofHours(24)),
    FINISHED(Duration.ofDays(7));

    private final Duration syncTtl;

    AiringStatus(Duration syncTtl) {
        this.syncTtl = syncTtl;
    }

    public Duration syncTtl() {
        return syncTtl;
    }
}
