package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrivacyPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");
    private final PrivacyPolicy policy = new PrivacyPolicy();

    @Test
    void silentBlockAndPendingDeletionAlwaysReturn404() {
        User owner = activeUser(Visibility.PUBLIC, Visibility.PUBLIC);
        UUID viewer = UUID.randomUUID();

        assertThatThrownBy(() -> policy.evaluateListAndNotesAccess(viewer, owner, true, true))
                .isInstanceOf(ResourceNotFoundException.class);

        owner.requestDeletion("Sakura01", NOW);
        assertThatThrownBy(() -> policy.evaluateListAndNotesAccess(viewer, owner, false, true))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void enforcesListAndNotesVisibilityRules() {
        UUID viewer = UUID.randomUUID();

        User privateOwner = activeUser(Visibility.PRIVATE, Visibility.PRIVATE);
        assertThat(policy.evaluateListAndNotesAccess(privateOwner.getId(), privateOwner, false, false)).isTrue();

        assertThatThrownBy(() -> policy.evaluateListAndNotesAccess(viewer, privateOwner, false, true))
                .isInstanceOf(AccessDeniedDomainException.class)
                .hasFieldOrPropertyWithValue("errorCode", "LIST_PRIVATE");

        User friendsOwner = activeUser(Visibility.FRIENDS_ONLY, Visibility.PRIVATE);
        assertThatThrownBy(() -> policy.evaluateListAndNotesAccess(viewer, friendsOwner, false, false))
                .isInstanceOf(AccessDeniedDomainException.class);
        assertThat(policy.evaluateListAndNotesAccess(viewer, friendsOwner, false, true)).isFalse();

        User publicOwner = activeUser(Visibility.PUBLIC, Visibility.FRIENDS_ONLY);
        assertThat(policy.evaluateListAndNotesAccess(viewer, publicOwner, false, false)).isFalse();
        assertThat(policy.evaluateListAndNotesAccess(viewer, publicOwner, false, true)).isTrue();
    }

    private User activeUser(Visibility listVis, Visibility notesVis) {
        User user = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW);
        user.completeOnboarding("Sakura01");
        user.updateProfile(false, null, listVis, notesVis);
        return user;
    }
}
