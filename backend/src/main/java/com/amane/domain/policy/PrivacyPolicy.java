package com.amane.domain.policy;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain policy enforcing list/notes privacy (RN-024, RN-025) and silent blocks (RN-031, ADR-007).
 */
public class PrivacyPolicy {

    /**
     * Validates whether viewerId may read owner's anime list and returns whether private notes are visible.
     *
     * @return true if notes should be included; false if notes must be masked to null (RN-025)
     * @throws ResourceNotFoundException (404) if owner is missing, not ACTIVE, or blocked in either direction (RN-031)
     * @throws AccessDeniedDomainException (403) if list visibility forbids the viewer (RN-024)
     */
    public boolean evaluateListAndNotesAccess(
            UUID viewerId,
            User owner,
            boolean blockedInEitherDirection,
            boolean areAcceptedFriends
    ) {
        Objects.requireNonNull(viewerId, "viewerId must not be null");
        if (owner == null || owner.getAccountStatus() != AccountStatus.ACTIVE || blockedInEitherDirection) {
            throw new ResourceNotFoundException("USER_NOT_FOUND", "User not found.");
        }
        if (viewerId.equals(owner.getId())) {
            return true;
        }

        Visibility listVisibility = owner.getListVisibility();
        if (listVisibility == Visibility.PRIVATE
                || (listVisibility == Visibility.FRIENDS_ONLY && !areAcceptedFriends)) {
            throw new AccessDeniedDomainException(
                    "LIST_PRIVATE",
                    "This user's anime list is not accessible under their privacy settings."
            );
        }

        Visibility notesVisibility = owner.getNotesVisibility();
        return switch (notesVisibility) {
            case PUBLIC -> true;
            case FRIENDS_ONLY -> areAcceptedFriends;
            case PRIVATE -> false;
        };
    }
}
