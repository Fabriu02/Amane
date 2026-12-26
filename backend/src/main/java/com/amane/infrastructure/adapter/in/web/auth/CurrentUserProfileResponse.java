package com.amane.infrastructure.adapter.in.web.auth;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import java.time.Instant;
import java.util.UUID;

/**
 * Matches OpenAPI schema CurrentUserProfile (F-AUTH-001, F-TRK-006).
 */
public record CurrentUserProfileResponse(
        UUID id,
        String username,
        String email,
        AccountStatus accountStatus,
        String bio,
        Visibility listVisibility,
        Visibility notesVisibility,
        Instant createdAt,
        Instant lastLoginAt,
        Instant scheduledDeletionAt
) {
    public static CurrentUserProfileResponse from(User user) {
        return new CurrentUserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getAccountStatus(),
                user.getBio(),
                user.getListVisibility(),
                user.getNotesVisibility(),
                user.getCreatedAt(),
                user.getLastLoginAt(),
                user.getScheduledDeletionAt()
        );
    }
}
