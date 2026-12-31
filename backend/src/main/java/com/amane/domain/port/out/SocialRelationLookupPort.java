package com.amane.domain.port.out;

import com.amane.domain.model.FriendshipStatus;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only lookup port for friendship and block status used by PrivacyPolicy (RN-024..025, RN-031)
 * and public profile contextual relationship (ADR-013).
 */
public interface SocialRelationLookupPort {

    boolean isBlockedInEitherDirection(UUID userA, UUID userB);

    boolean areAcceptedFriends(UUID userA, UUID userB);

    /**
     * Returns the active (ACCEPTED or PENDING) friendship between two distinct users, if any.
     */
    default Optional<ActiveFriendship> findActiveFriendshipBetween(UUID userA, UUID userB) {
        return Optional.empty();
    }

    record ActiveFriendship(
            UUID id,
            UUID requesterId,
            UUID addresseeId,
            FriendshipStatus status
    ) {
    }
}
