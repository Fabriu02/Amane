package com.amane.domain.port.out;

import com.amane.domain.model.Friendship;
import com.amane.domain.model.FriendshipFilter;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for bilateral friendships, quotas, and cooldown checks (ADR-005, RN-029..032).
 */
public interface FriendshipRepositoryPort {

    Optional<Friendship> findById(UUID id);

    boolean existsActiveBetween(UUID userA, UUID userB);

    boolean existsRecentCooldown(UUID requesterId, UUID addresseeId, Instant since);

    long countOutgoingPending(UUID requesterId);

    long countSentSince(UUID requesterId, Instant since);

    Friendship save(Friendship friendship);

    void deleteById(UUID id);

    void deleteAllBetween(UUID userA, UUID userB);

    FriendshipPage findByUser(UUID userId, FriendshipFilter filter, int page, int size);

    record FriendshipPage(
            List<Friendship> content,
            long totalElements,
            int totalPages
    ) {
    }
}
