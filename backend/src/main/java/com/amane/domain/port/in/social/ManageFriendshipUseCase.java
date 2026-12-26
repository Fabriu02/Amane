package com.amane.domain.port.in.social;

import com.amane.domain.model.FriendshipFilter;
import com.amane.domain.model.FriendshipStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Manages bilateral friendships, quotas, 24h cooldowns, and dissolution (F-SOC-001, F-SOC-004..005, RN-029..032).
 */
public interface ManageFriendshipUseCase {

    FriendshipView sendFriendRequest(UUID requesterId, String targetUsername);

    FriendshipView acceptFriendRequest(UUID actorUserId, UUID friendshipId);

    void rejectFriendRequest(UUID actorUserId, UUID friendshipId);

    void cancelOrDissolveFriendship(UUID actorUserId, UUID friendshipId);

    FriendshipPageResult listFriendships(UUID userId, FriendshipFilter filter, int page, int size);

    record FriendshipView(
            UUID id,
            UUID friendUserId,
            String friendUsername,
            FriendshipStatus status,
            Instant createdAt
    ) {
    }

    record FriendshipPageResult(
            List<FriendshipView> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
