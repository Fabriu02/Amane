package com.amane.domain.port.out;

import java.util.UUID;

/**
 * Persistence port executing irreversible GDPR data purge for expired accounts (RN-022).
 */
public interface GdprPurgePort {

    /**
     * Purges user identities, preferences, notifications, anime entries, friendships,
     * user blocks, and PENDING recommendations (in both directions), and sets
     * sender_id = NULL on ACCEPTED recommendations authored by this user.
     */
    void purgePersonalDataAndOrphans(UUID userId);
}
