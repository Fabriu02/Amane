package com.amane.application.service;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.QuotaExceededException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.Friendship;
import com.amane.domain.model.FriendshipFilter;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.User;
import com.amane.domain.model.UserBlock;
import com.amane.domain.port.in.social.ManageFriendshipUseCase;
import com.amane.domain.port.in.social.ManageUserBlockUseCase;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.FriendshipRepositoryPort;
import com.amane.domain.port.out.FriendshipRepositoryPort.FriendshipPage;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.RecommendationRepositoryPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserBlockRepositoryPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates silent user blocks, bilateral friendships, 24h cooldowns, and quotas (F-SOC-001, F-SOC-004..006, RN-029..032).
 */
@Service
public class SocialService implements ManageUserBlockUseCase, ManageFriendshipUseCase {

    public static final int MAX_PENDING_OUTGOING_REQUESTS = 20;
    public static final int MAX_DAILY_FRIEND_REQUESTS = 25;
    public static final int COOLDOWN_HOURS = 24;

    private final UserRepositoryPort userRepositoryPort;
    private final FriendshipRepositoryPort friendshipRepositoryPort;
    private final UserBlockRepositoryPort userBlockRepositoryPort;
    private final RecommendationRepositoryPort recommendationRepositoryPort;
    private final SocialRelationLookupPort socialRelationLookupPort;
    private final NotificationService notificationService;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;

    public SocialService(
            UserRepositoryPort userRepositoryPort,
            FriendshipRepositoryPort friendshipRepositoryPort,
            UserBlockRepositoryPort userBlockRepositoryPort,
            RecommendationRepositoryPort recommendationRepositoryPort,
            SocialRelationLookupPort socialRelationLookupPort,
            NotificationService notificationService,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort
    ) {
        this.userRepositoryPort = userRepositoryPort;
        this.friendshipRepositoryPort = friendshipRepositoryPort;
        this.userBlockRepositoryPort = userBlockRepositoryPort;
        this.recommendationRepositoryPort = recommendationRepositoryPort;
        this.socialRelationLookupPort = socialRelationLookupPort;
        this.notificationService = notificationService;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
    }

    @Override
    @Transactional
    public void blockUser(UUID blockerId, String targetUsername) {
        User target = findActiveUserOrNotFound(targetUsername);
        if (blockerId.equals(target.getId())) {
            throw new DomainRuleViolationException("SELF_BLOCK_NOT_ALLOWED", "Cannot block yourself.");
        }
        if (!userBlockRepositoryPort.existsByBlockerAndBlocked(blockerId, target.getId())) {
            userBlockRepositoryPort.save(new UserBlock(
                    idGeneratorPort.nextId(),
                    blockerId,
                    target.getId(),
                    clockPort.nowUtc()
            ));
        }
        // RN-031: silently dissolve any friendship and purge PENDING recommendations in both directions
        friendshipRepositoryPort.deleteAllBetween(blockerId, target.getId());
        recommendationRepositoryPort.deletePendingBetween(blockerId, target.getId());
    }

    @Override
    @Transactional
    public void unblockUser(UUID blockerId, UUID blockedUserId) {
        if (!userBlockRepositoryPort.existsByBlockerAndBlocked(blockerId, blockedUserId)) {
            throw new ResourceNotFoundException("BLOCK_NOT_FOUND", "Block entry not found.");
        }
        userBlockRepositoryPort.deleteByBlockerAndBlocked(blockerId, blockedUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlockedUserView> listBlockedUsers(UUID blockerId) {
        return userBlockRepositoryPort.findByBlockerId(blockerId).stream()
                .map(block -> {
                    String username = userRepositoryPort.findById(block.blockedId())
                            .map(User::getUsername)
                            .orElse("deleted");
                    return new BlockedUserView(block.blockedId(), username, block.createdAt());
                })
                .toList();
    }

    @Override
    @Transactional
    public FriendshipView sendFriendRequest(UUID requesterId, String targetUsername) {
        User requester = loadUserOrThrow(requesterId);
        User target = findActiveUserOrNotFound(targetUsername);
        if (requesterId.equals(target.getId())) {
            throw new DomainRuleViolationException("SELF_FRIENDSHIP_NOT_ALLOWED", "Cannot send a friend request to yourself.");
        }
        if (socialRelationLookupPort.isBlockedInEitherDirection(requesterId, target.getId())) {
            throw new ResourceNotFoundException("USER_NOT_FOUND", "User not found.");
        }
        if (friendshipRepositoryPort.existsActiveBetween(requesterId, target.getId())) {
            throw new ConflictException("FRIENDSHIP_ALREADY_EXISTS", "A pending or accepted friendship already exists.");
        }

        Instant now = clockPort.nowUtc();
        Instant windowStart = now.minus(COOLDOWN_HOURS, ChronoUnit.HOURS);

        if (friendshipRepositoryPort.existsRecentCooldown(requesterId, target.getId(), windowStart)) {
            throw new DomainRuleViolationException(
                    "FRIENDSHIP_COOLDOWN_ACTIVE",
                    "You must wait 24 hours before sending another friend request to this user (RN-029)."
            );
        }
        if (friendshipRepositoryPort.countOutgoingPending(requesterId) >= MAX_PENDING_OUTGOING_REQUESTS) {
            throw new QuotaExceededException(
                    "FRIEND_REQUEST_PENDING_QUOTA_EXCEEDED",
                    "Maximum of 20 simultaneous pending outgoing friend requests reached (RN-032).",
                    3600
            );
        }
        if (friendshipRepositoryPort.countSentSince(requesterId, windowStart) >= MAX_DAILY_FRIEND_REQUESTS) {
            throw new QuotaExceededException(
                    "FRIEND_REQUEST_DAILY_QUOTA_EXCEEDED",
                    "Maximum of 25 friend requests in a 24-hour rolling window reached (RN-032).",
                    3600
            );
        }

        Friendship saved = friendshipRepositoryPort.save(
                Friendship.createPending(idGeneratorPort.nextId(), requesterId, target.getId(), now)
        );
        notificationService.notifyUser(
                target.getId(),
                NotificationType.FRIEND_REQUEST_RECEIVED,
                "Nueva solicitud de amistad",
                requester.getUsername() + " quiere agregarte como amigo en Amane.",
                "/amigos"
        );
        return new FriendshipView(saved.getId(), target.getId(), target.getUsername(), saved.getStatus(), saved.getCreatedAt());
    }

    @Override
    @Transactional
    public FriendshipView acceptFriendRequest(UUID actorUserId, UUID friendshipId) {
        Friendship friendship = loadFriendshipOrThrow(friendshipId);
        friendship.accept(actorUserId, clockPort.nowUtc());
        Friendship saved = friendshipRepositoryPort.save(friendship);

        User actor = loadUserOrThrow(actorUserId);
        User requester = loadUserOrThrow(saved.getRequesterId());
        notificationService.notifyUser(
                requester.getId(),
                NotificationType.FRIEND_REQUEST_ACCEPTED,
                "Solicitud de amistad aceptada",
                actor.getUsername() + " aceptó tu solicitud de amistad.",
                "/amigos"
        );
        return new FriendshipView(saved.getId(), requester.getId(), requester.getUsername(), saved.getStatus(), saved.getCreatedAt());
    }

    @Override
    @Transactional
    public void rejectFriendRequest(UUID actorUserId, UUID friendshipId) {
        Friendship friendship = loadFriendshipOrThrow(friendshipId);
        friendship.reject(actorUserId, clockPort.nowUtc());
        friendshipRepositoryPort.save(friendship);
    }

    @Override
    @Transactional
    public void cancelOrDissolveFriendship(UUID actorUserId, UUID friendshipId) {
        Friendship friendship = loadFriendshipOrThrow(friendshipId);
        if (!friendship.involves(actorUserId)) {
            throw new AccessDeniedDomainException("NOT_FRIENDSHIP_PARTICIPANT", "You are not part of this friendship.");
        }
        if (friendship.getStatus() == FriendshipStatus.PENDING) {
            // RN-029: retains CANCELLED record for 24h cooldown
            friendship.cancelPending(actorUserId, clockPort.nowUtc());
            friendshipRepositoryPort.save(friendship);
            return;
        }
        if (friendship.getStatus() == FriendshipStatus.ACCEPTED) {
            // RN-030: bilateral dissolution revokes access and purges PENDING recommendations in both directions
            friendshipRepositoryPort.deleteById(friendship.getId());
            recommendationRepositoryPort.deletePendingBetween(friendship.getRequesterId(), friendship.getAddresseeId());
            return;
        }
        throw new DomainRuleViolationException("FRIENDSHIP_NOT_ACTIVE", "Friendship is neither PENDING nor ACCEPTED.");
    }

    @Override
    @Transactional(readOnly = true)
    public FriendshipPageResult listFriendships(UUID userId, FriendshipFilter filter, int page, int size) {
        FriendshipFilter effective = filter == null ? FriendshipFilter.ACCEPTED : filter;
        FriendshipPage result = friendshipRepositoryPort.findByUser(userId, effective, page, size);
        List<FriendshipView> views = result.content().stream()
                .map(f -> {
                    UUID otherId = f.otherUserId(userId);
                    String otherUsername = userRepositoryPort.findById(otherId)
                            .map(User::getUsername)
                            .orElse("deleted");
                    return new FriendshipView(f.getId(), otherId, otherUsername, f.getStatus(), f.getCreatedAt());
                })
                .toList();
        return new FriendshipPageResult(views, page, size, result.totalElements(), result.totalPages());
    }

    private User findActiveUserOrNotFound(String username) {
        return userRepositoryPort.findByUsernameIgnoreCase(username)
                .filter(u -> u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found."));
    }

    private User loadUserOrThrow(UUID userId) {
        return userRepositoryPort.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found."));
    }

    private Friendship loadFriendshipOrThrow(UUID friendshipId) {
        return friendshipRepositoryPort.findById(friendshipId)
                .orElseThrow(() -> new ResourceNotFoundException("FRIENDSHIP_NOT_FOUND", "Friendship not found."));
    }
}
