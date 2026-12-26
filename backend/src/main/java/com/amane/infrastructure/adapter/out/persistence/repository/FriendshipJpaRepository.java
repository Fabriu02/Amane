package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.domain.model.FriendshipStatus;
import com.amane.infrastructure.adapter.out.persistence.entity.FriendshipJpaEntity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FriendshipJpaRepository extends JpaRepository<FriendshipJpaEntity, UUID> {

    long countByRequesterIdAndStatus(UUID requesterId, FriendshipStatus status);

    long countByRequesterIdAndCreatedAtGreaterThanEqual(UUID requesterId, Instant since);

    Page<FriendshipJpaEntity> findByAddresseeIdAndStatusOrderByCreatedAtDesc(
            UUID addresseeId,
            FriendshipStatus status,
            Pageable pageable
    );

    Page<FriendshipJpaEntity> findByRequesterIdAndStatusOrderByCreatedAtDesc(
            UUID requesterId,
            FriendshipStatus status,
            Pageable pageable
    );
}
