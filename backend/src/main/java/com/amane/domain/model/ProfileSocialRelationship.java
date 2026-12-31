package com.amane.domain.model;

/**
 * Contextual friendship relationship between a profile viewer and the profile owner
 * (F-PRF-003, ADR-013).
 */
public enum ProfileSocialRelationship {
    SELF,
    NONE,
    FRIENDS,
    PENDING_OUTGOING,
    PENDING_INCOMING
}
