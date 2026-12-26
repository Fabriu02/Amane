package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.domain.model.RecommendationStatus;
import com.amane.infrastructure.adapter.out.persistence.entity.RecommendationJpaEntity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendationJpaRepository extends JpaRepository<RecommendationJpaEntity, UUID> {

    boolean existsByRecipientIdAndAnimeIdAndStatus(UUID recipientId, UUID animeId, RecommendationStatus status);

    long countBySenderIdAndRecipientIdAndStatus(UUID senderId, UUID recipientId, RecommendationStatus status);

    long countBySenderIdAndSentAtGreaterThanEqual(UUID senderId, Instant since);

    Page<RecommendationJpaEntity> findByRecipientIdOrderBySentAtDesc(UUID recipientId, Pageable pageable);

    Page<RecommendationJpaEntity> findByRecipientIdAndStatusOrderBySentAtDesc(
            UUID recipientId,
            RecommendationStatus status,
            Pageable pageable
    );

    Page<RecommendationJpaEntity> findBySenderIdOrderBySentAtDesc(UUID senderId, Pageable pageable);

    Page<RecommendationJpaEntity> findBySenderIdAndStatusOrderBySentAtDesc(
            UUID senderId,
            RecommendationStatus status,
            Pageable pageable
    );
}
