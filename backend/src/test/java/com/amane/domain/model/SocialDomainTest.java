package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SocialDomainTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Test
    void friendshipEnforcesSelfCheckActorRolesAndTransitions() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        assertThatThrownBy(() -> Friendship.createPending(UUID.randomUUID(), alice, alice, NOW))
                .isInstanceOf(DomainRuleViolationException.class);

        Friendship pending = Friendship.createPending(UUID.randomUUID(), alice, bob, NOW);
        assertThat(pending.involves(alice)).isTrue();
        assertThat(pending.otherUserId(alice)).isEqualTo(bob);

        // Sender cannot accept own request
        assertThatThrownBy(() -> pending.accept(alice, NOW))
                .isInstanceOf(AccessDeniedDomainException.class);

        pending.accept(bob, NOW);
        assertThat(pending.getStatus()).isEqualTo(FriendshipStatus.ACCEPTED);

        // Already accepted cannot be rejected
        assertThatThrownBy(() -> pending.reject(bob, NOW))
                .isInstanceOf(DomainRuleViolationException.class);

        Friendship second = Friendship.createPending(UUID.randomUUID(), alice, bob, NOW);
        second.cancelPending(alice, NOW);
        assertThat(second.getStatus()).isEqualTo(FriendshipStatus.CANCELLED);
    }

    @Test
    void recommendationEnforcesSelfCheckReasonBoundsAndResolution() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID anime = UUID.randomUUID();

        assertThatThrownBy(() -> Recommendation.createPending(UUID.randomUUID(), alice, alice, anime, "Great show to watch!", NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "SELF_RECOMMENDATION_NOT_ALLOWED");

        assertThatThrownBy(() -> Recommendation.createPending(UUID.randomUUID(), alice, bob, anime, "Too short", NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_RECOMMENDATION_REASON");

        Recommendation rec = Recommendation.createPending(UUID.randomUUID(), alice, bob, anime, "Amazing animation and story!", NOW);
        assertThatThrownBy(() -> rec.accept(alice, NOW))
                .isInstanceOf(AccessDeniedDomainException.class);

        rec.accept(bob, NOW);
        assertThat(rec.getStatus()).isEqualTo(RecommendationStatus.ACCEPTED);
        assertThatThrownBy(() -> rec.dismiss(bob, NOW))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void userBlockRejectsSelfBlockAndNotificationMarksRead() {
        UUID alice = UUID.randomUUID();
        assertThatThrownBy(() -> new UserBlock(UUID.randomUUID(), alice, alice, NOW))
                .isInstanceOf(DomainRuleViolationException.class);

        Notification notif = Notification.createUnread(
                UUID.randomUUID(), alice, NotificationType.RECOMMENDATION_RECEIVED,
                "Nueva recomendación", "Bob te recomendó Frieren", "/buzon", NOW
        );
        assertThat(notif.isRead()).isFalse();
        notif.markAsRead();
        assertThat(notif.isRead()).isTrue();
    }
}
