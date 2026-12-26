package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.Friendship;
import com.amane.domain.model.FriendshipFilter;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.UserBlock;
import com.amane.domain.port.out.FriendshipRepositoryPort;
import com.amane.domain.port.out.UserBlockRepositoryPort;
import com.amane.infrastructure.adapter.out.persistence.entity.FriendshipJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.UserBlockJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.FriendshipJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.UserBlockJpaRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * JPA persistence adapter for friendships and silent user blocks (ADR-005).
 */
@Component
public class FriendshipBlockPersistenceAdapter implements FriendshipRepositoryPort, UserBlockRepositoryPort {

    private final FriendshipJpaRepository friendshipJpaRepository;
    private final UserBlockJpaRepository userBlockJpaRepository;
    private final EntityManager entityManager;

    public FriendshipBlockPersistenceAdapter(
            FriendshipJpaRepository friendshipJpaRepository,
            UserBlockJpaRepository userBlockJpaRepository,
            EntityManager entityManager
    ) {
        this.friendshipJpaRepository = friendshipJpaRepository;
        this.userBlockJpaRepository = userBlockJpaRepository;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Friendship> findById(UUID id) {
        return friendshipJpaRepository.findById(id).map(this::toFriendship);
    }

    @Override
    public boolean existsActiveBetween(UUID userA, UUID userB) {
        Number count = (Number) entityManager.createNativeQuery("""
                SELECT COUNT(*) FROM friendships
                WHERE status IN ('PENDING', 'ACCEPTED')
                  AND ((requester_id = :a AND addressee_id = :b)
                    OR (requester_id = :b AND addressee_id = :a))
                """)
                .setParameter("a", userA)
                .setParameter("b", userB)
                .getSingleResult();
        return count.longValue() > 0;
    }

    @Override
    public boolean existsRecentCooldown(UUID requesterId, UUID addresseeId, Instant since) {
        Number count = (Number) entityManager.createNativeQuery("""
                SELECT COUNT(*) FROM friendships
                WHERE requester_id = :requesterId
                  AND addressee_id = :addresseeId
                  AND status IN ('REJECTED', 'CANCELLED')
                  AND resolved_at >= :since
                """)
                .setParameter("requesterId", requesterId)
                .setParameter("addresseeId", addresseeId)
                .setParameter("since", since)
                .getSingleResult();
        return count.longValue() > 0;
    }

    @Override
    public long countOutgoingPending(UUID requesterId) {
        return friendshipJpaRepository.countByRequesterIdAndStatus(requesterId, FriendshipStatus.PENDING);
    }

    @Override
    public long countSentSince(UUID requesterId, Instant since) {
        return friendshipJpaRepository.countByRequesterIdAndCreatedAtGreaterThanEqual(requesterId, since);
    }

    @Override
    public Friendship save(Friendship friendship) {
        FriendshipJpaEntity saved = friendshipJpaRepository.save(new FriendshipJpaEntity(
                friendship.getId(),
                friendship.getRequesterId(),
                friendship.getAddresseeId(),
                friendship.getStatus(),
                friendship.getCreatedAt(),
                friendship.getResolvedAt()
        ));
        return toFriendship(saved);
    }

    @Override
    public void deleteById(UUID id) {
        friendshipJpaRepository.deleteById(id);
    }

    @Override
    public void deleteAllBetween(UUID userA, UUID userB) {
        entityManager.createNativeQuery("""
                DELETE FROM friendships
                WHERE (requester_id = :a AND addressee_id = :b)
                   OR (requester_id = :b AND addressee_id = :a)
                """)
                .setParameter("a", userA)
                .setParameter("b", userB)
                .executeUpdate();
    }

    @Override
    @SuppressWarnings("unchecked")
    public FriendshipPage findByUser(UUID userId, FriendshipFilter filter, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        if (filter == FriendshipFilter.PENDING_INCOMING) {
            Page<FriendshipJpaEntity> res = friendshipJpaRepository
                    .findByAddresseeIdAndStatusOrderByCreatedAtDesc(userId, FriendshipStatus.PENDING, pageable);
            return new FriendshipPage(res.getContent().stream().map(this::toFriendship).toList(),
                    res.getTotalElements(), res.getTotalPages());
        }
        if (filter == FriendshipFilter.PENDING_OUTGOING) {
            Page<FriendshipJpaEntity> res = friendshipJpaRepository
                    .findByRequesterIdAndStatusOrderByCreatedAtDesc(userId, FriendshipStatus.PENDING, pageable);
            return new FriendshipPage(res.getContent().stream().map(this::toFriendship).toList(),
                    res.getTotalElements(), res.getTotalPages());
        }
        long total = ((Number) entityManager.createNativeQuery("""
                SELECT COUNT(*) FROM friendships
                WHERE status = 'ACCEPTED' AND (requester_id = :uid OR addressee_id = :uid)
                """).setParameter("uid", userId).getSingleResult()).longValue();
        List<FriendshipJpaEntity> entities = entityManager.createNativeQuery("""
                SELECT * FROM friendships
                WHERE status = 'ACCEPTED' AND (requester_id = :uid OR addressee_id = :uid)
                ORDER BY created_at DESC
                LIMIT :limit OFFSET :offset
                """, FriendshipJpaEntity.class)
                .setParameter("uid", userId)
                .setParameter("limit", size)
                .setParameter("offset", page * size)
                .getResultList();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new FriendshipPage(entities.stream().map(this::toFriendship).toList(), total, totalPages);
    }

    @Override
    public boolean existsByBlockerAndBlocked(UUID blockerId, UUID blockedId) {
        return userBlockJpaRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId);
    }

    @Override
    public UserBlock save(UserBlock block) {
        UserBlockJpaEntity saved = userBlockJpaRepository.save(new UserBlockJpaEntity(
                block.id(), block.blockerId(), block.blockedId(), block.createdAt()
        ));
        return new UserBlock(saved.getId(), saved.getBlockerId(), saved.getBlockedId(), saved.getCreatedAt());
    }

    @Override
    public void deleteByBlockerAndBlocked(UUID blockerId, UUID blockedId) {
        userBlockJpaRepository.deleteByBlockerIdAndBlockedId(blockerId, blockedId);
    }

    @Override
    public List<UserBlock> findByBlockerId(UUID blockerId) {
        return userBlockJpaRepository.findByBlockerIdOrderByCreatedAtDesc(blockerId).stream()
                .map(e -> new UserBlock(e.getId(), e.getBlockerId(), e.getBlockedId(), e.getCreatedAt()))
                .toList();
    }

    private Friendship toFriendship(FriendshipJpaEntity e) {
        return new Friendship(e.getId(), e.getRequesterId(), e.getAddresseeId(), e.getStatus(), e.getCreatedAt(), e.getResolvedAt());
    }
}
