package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.QuotaExceededException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.Friendship;
import com.amane.domain.model.FriendshipFilter;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.User;
import com.amane.domain.model.UserBlock;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.FriendshipRepositoryPort;
import com.amane.domain.port.out.FriendshipRepositoryPort.FriendshipPage;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.RecommendationRepositoryPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserBlockRepositoryPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SocialServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private UserRepositoryPort userRepositoryPort;
    private FriendshipRepositoryPort friendshipRepositoryPort;
    private UserBlockRepositoryPort userBlockRepositoryPort;
    private RecommendationRepositoryPort recommendationRepositoryPort;
    private SocialRelationLookupPort socialRelationLookupPort;
    private NotificationService notificationService;
    private SocialService service;

    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        userRepositoryPort = mock(UserRepositoryPort.class);
        friendshipRepositoryPort = mock(FriendshipRepositoryPort.class);
        userBlockRepositoryPort = mock(UserBlockRepositoryPort.class);
        recommendationRepositoryPort = mock(RecommendationRepositoryPort.class);
        socialRelationLookupPort = mock(SocialRelationLookupPort.class);
        notificationService = mock(NotificationService.class);
        IdGeneratorPort idGen = UUID::randomUUID;
        ClockPort clock = () -> NOW;

        service = new SocialService(
                userRepositoryPort,
                friendshipRepositoryPort,
                userBlockRepositoryPort,
                recommendationRepositoryPort,
                socialRelationLookupPort,
                notificationService,
                idGen,
                clock
        );

        alice = activeUser("Alice01");
        bob = activeUser("Bob01");
        when(userRepositoryPort.findById(alice.getId())).thenReturn(Optional.of(alice));
        when(userRepositoryPort.findById(bob.getId())).thenReturn(Optional.of(bob));
        when(userRepositoryPort.findByUsernameIgnoreCase("Bob01")).thenReturn(Optional.of(bob));
    }

    @Test
    void blockSilentlyDissolvesFriendshipAndPurgesPendingRecommendations() {
        when(userBlockRepositoryPort.existsByBlockerAndBlocked(alice.getId(), bob.getId())).thenReturn(false);

        service.blockUser(alice.getId(), "Bob01");

        verify(userBlockRepositoryPort).save(any(UserBlock.class));
        verify(friendshipRepositoryPort).deleteAllBetween(alice.getId(), bob.getId());
        verify(recommendationRepositoryPort).deletePendingBetween(alice.getId(), bob.getId());

        when(userBlockRepositoryPort.findByBlockerId(alice.getId()))
                .thenReturn(List.of(new UserBlock(UUID.randomUUID(), alice.getId(), bob.getId(), NOW)));
        assertThat(service.listBlockedUsers(alice.getId())).hasSize(1);

        when(userBlockRepositoryPort.existsByBlockerAndBlocked(alice.getId(), bob.getId())).thenReturn(true);
        service.unblockUser(alice.getId(), bob.getId());
        verify(userBlockRepositoryPort).deleteByBlockerAndBlocked(alice.getId(), bob.getId());
    }

    @Test
    void sendFriendRequestEnforcesBlocksDuplicatesCooldownAndQuotas() {
        // Blocked -> 404 silent
        when(socialRelationLookupPort.isBlockedInEitherDirection(alice.getId(), bob.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.sendFriendRequest(alice.getId(), "Bob01"))
                .isInstanceOf(ResourceNotFoundException.class);
        when(socialRelationLookupPort.isBlockedInEitherDirection(alice.getId(), bob.getId())).thenReturn(false);

        // Already active -> 409
        when(friendshipRepositoryPort.existsActiveBetween(alice.getId(), bob.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.sendFriendRequest(alice.getId(), "Bob01"))
                .isInstanceOf(ConflictException.class);
        when(friendshipRepositoryPort.existsActiveBetween(alice.getId(), bob.getId())).thenReturn(false);

        // 24h cooldown -> 422 (RN-029)
        when(friendshipRepositoryPort.existsRecentCooldown(eq(alice.getId()), eq(bob.getId()), any())).thenReturn(true);
        assertThatThrownBy(() -> service.sendFriendRequest(alice.getId(), "Bob01"))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "FRIENDSHIP_COOLDOWN_ACTIVE");
        when(friendshipRepositoryPort.existsRecentCooldown(eq(alice.getId()), eq(bob.getId()), any())).thenReturn(false);

        // 20 pending quota -> 429 (RN-032)
        when(friendshipRepositoryPort.countOutgoingPending(alice.getId())).thenReturn(20L);
        assertThatThrownBy(() -> service.sendFriendRequest(alice.getId(), "Bob01"))
                .isInstanceOf(QuotaExceededException.class);
        when(friendshipRepositoryPort.countOutgoingPending(alice.getId())).thenReturn(0L);

        // 25 daily quota -> 429 (RN-032)
        when(friendshipRepositoryPort.countSentSince(eq(alice.getId()), any())).thenReturn(25L);
        assertThatThrownBy(() -> service.sendFriendRequest(alice.getId(), "Bob01"))
                .isInstanceOf(QuotaExceededException.class);
        when(friendshipRepositoryPort.countSentSince(eq(alice.getId()), any())).thenReturn(0L);

        // Happy path
        when(friendshipRepositoryPort.save(any(Friendship.class))).thenAnswer(inv -> inv.getArgument(0));
        var view = service.sendFriendRequest(alice.getId(), "Bob01");
        assertThat(view.status()).isEqualTo(FriendshipStatus.PENDING);
        verify(notificationService).notifyUser(eq(bob.getId()), eq(NotificationType.FRIEND_REQUEST_RECEIVED), any(), any(), eq("/amigos"));
    }

    @Test
    void acceptRejectCancelAndDissolveWorkCorrectly() {
        Friendship pending = Friendship.createPending(UUID.randomUUID(), alice.getId(), bob.getId(), NOW);
        when(friendshipRepositoryPort.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(friendshipRepositoryPort.save(any(Friendship.class))).thenAnswer(inv -> inv.getArgument(0));

        // Accept notifies requester
        var accepted = service.acceptFriendRequest(bob.getId(), pending.getId());
        assertThat(accepted.status()).isEqualTo(FriendshipStatus.ACCEPTED);
        verify(notificationService).notifyUser(eq(alice.getId()), eq(NotificationType.FRIEND_REQUEST_ACCEPTED), any(), any(), eq("/amigos"));

        // Dissolve deletes friendship and purges PENDING recommendations (RN-030)
        service.cancelOrDissolveFriendship(alice.getId(), pending.getId());
        verify(friendshipRepositoryPort).deleteById(pending.getId());
        verify(recommendationRepositoryPort).deletePendingBetween(alice.getId(), bob.getId());

        // Reject retains REJECTED row for 24h cooldown (RN-029)
        Friendship second = Friendship.createPending(UUID.randomUUID(), alice.getId(), bob.getId(), NOW);
        when(friendshipRepositoryPort.findById(second.getId())).thenReturn(Optional.of(second));
        service.rejectFriendRequest(bob.getId(), second.getId());
        assertThat(second.getStatus()).isEqualTo(FriendshipStatus.REJECTED);

        // Cancel retains CANCELLED row
        Friendship third = Friendship.createPending(UUID.randomUUID(), alice.getId(), bob.getId(), NOW);
        when(friendshipRepositoryPort.findById(third.getId())).thenReturn(Optional.of(third));
        service.cancelOrDissolveFriendship(alice.getId(), third.getId());
        assertThat(third.getStatus()).isEqualTo(FriendshipStatus.CANCELLED);

        when(friendshipRepositoryPort.findByUser(alice.getId(), FriendshipFilter.ACCEPTED, 0, 20))
                .thenReturn(new FriendshipPage(List.of(pending), 1, 1));
        assertThat(service.listFriendships(alice.getId(), null, 0, 20).content()).hasSize(1);
    }

    private User activeUser(String username) {
        User u = User.createPendingOnboarding(UUID.randomUUID(), username + "@example.com", NOW);
        u.completeOnboarding(username);
        return u;
    }
}
