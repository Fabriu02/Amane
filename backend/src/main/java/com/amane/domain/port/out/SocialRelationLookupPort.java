package com.amane.domain.port.out;

import java.util.UUID;

/**
 * Read-only lookup port for friendship and block status used by PrivacyPolicy (RN-024..025, RN-031).
 */
public interface SocialRelationLookupPort {

    boolean isBlockedInEitherDirection(UUID userA, UUID userB);

    boolean areAcceptedFriends(UUID userA, UUID userB);
}
