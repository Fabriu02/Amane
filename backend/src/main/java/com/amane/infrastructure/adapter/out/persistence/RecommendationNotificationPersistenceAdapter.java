package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.Notification;
import com.amane.domain.model.Recommendation;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.port.out.NotificationRepositoryPort;
import com.amane.domain.port.out.RecommendationRepositoryPort;
import com.amane.infrastructure.adapter.out.persistence.entity.NotificationJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.RecommendationJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.NotificationJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.RecommendationJpaRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * JPA persistence adapter for direct recommendations and In-App notifications (ADR-005).
 */
@Component
public class RecommendationNotificationPersistenceAdapter
        implements RecommendationRepositoryPort, NotificationRepositoryPort {

    private final RecommendationJpaRepository recommendationJpaRepository;
    private final NotificationJpaRepository notificationJpaRepository;
    private final EntityManager entityManager;

    public RecommendationNotificationPersistenceAdapter(
            RecommendationJpaRepository recommendationJpaRepository,
            NotificationJpaRepository notificationJpaRepository,
            EntityManager entityManager
    ) {
        this.recommendationJpaRepository = recommendationJpaRepository;
        this.notificationJpaRepository = notificationJpaRepository;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Recommendation> findById(UUID id) {
        return recommendationJpaRepository.findById(id).map(this::toRecommendation);
    }

    @Override
    public boolean existsPendingForRecipientAndAnime(UUID recipientId, UUID animeId) {
        return recommendationJpaRepository.existsByRecipientIdAndAnimeIdAndStatus(
                recipientId, animeId, RecommendationStatus.PENDING
        );
    }

    @Override
    public long countPendingFromSenderToRecipient(UUID senderId, UUID recipientId) {
        return recommendationJpaRepository.countBySenderIdAndRecipientIdAndStatus(
                senderId, recipientId, RecommendationStatus.PENDING
        );
    }

    @Override
    public long countSentSince(UUID senderId, Instant since) {
        return recommendationJpaRepository.countBySenderIdAndSentAtGreaterThanEqual(senderId, since);
    }

    @Override
    public Recommendation save(Recommendation rec) {
        RecommendationJpaEntity saved = recommendationJpaRepository.save(new RecommendationJpaEntity(
                rec.getId(),
                rec.getSenderId(),
                rec.getRecipientId(),
                rec.getAnimeId(),
                rec.getReason(),
                rec.getStatus(),
                rec.getSentAt(),
                rec.getResolvedAt()
        ));
        return toRecommendation(saved);
    }

    @Override
    public void deletePendingBetween(UUID userA, UUID userB) {
        entityManager.createNativeQuery("""
                DELETE FROM recommendations
                WHERE status = 'PENDING'
                  AND ((sender_id = :a AND recipient_id = :b)
                    OR (sender_id = :b AND recipient_id = :a))
                """)
                .setParameter("a", userA)
                .setParameter("b", userB)
                .executeUpdate();
    }

    @Override
    public RecommendationPage findInbox(
            UUID userId,
            RecommendationDirection direction,
            RecommendationStatus status,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<RecommendationJpaEntity> res;
        if (direction == RecommendationDirection.SENT) {
            res = status == null
                    ? recommendationJpaRepository.findBySenderIdOrderBySentAtDesc(userId, pageable)
                    : recommendationJpaRepository.findBySenderIdAndStatusOrderBySentAtDesc(userId, status, pageable);
        } else {
            res = status == null
                    ? recommendationJpaRepository.findByRecipientIdOrderBySentAtDesc(userId, pageable)
                    : recommendationJpaRepository.findByRecipientIdAndStatusOrderBySentAtDesc(userId, status, pageable);
        }
        return new RecommendationPage(
                res.getContent().stream().map(this::toRecommendation).toList(),
                res.getTotalElements(),
                res.getTotalPages()
        );
    }

    @Override
    public Notification save(Notification notification) {
        NotificationJpaEntity saved = notificationJpaRepository.save(new NotificationJpaEntity(
                notification.getId(),
                notification.getUserId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getActionUrl(),
                notification.isRead(),
                notification.getCreatedAt()
        ));
        return toNotification(saved);
    }

    @Override
    public Optional<Notification> findByIdAndUserId(UUID id, UUID userId) {
        return notificationJpaRepository.findByIdAndUserId(id, userId).map(this::toNotification);
    }

    @Override
    public long countUnread(UUID userId) {
        return notificationJpaRepository.countByUserIdAndReadFalse(userId);
    }

    @Override
    public NotificationPage findByUserId(UUID userId, boolean unreadOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<NotificationJpaEntity> res = unreadOnly
                ? notificationJpaRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId, pageable)
                : notificationJpaRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        return new NotificationPage(
                res.getContent().stream().map(this::toNotification).toList(),
                res.getTotalElements(),
                res.getTotalPages()
        );
    }

    private Recommendation toRecommendation(RecommendationJpaEntity e) {
        return new Recommendation(e.getId(), e.getSenderId(), e.getRecipientId(), e.getAnimeId(), e.getReason(), e.getStatus(), e.getSentAt(), e.getResolvedAt());
    }

    private Notification toNotification(NotificationJpaEntity e) {
        return new Notification(e.getId(), e.getUserId(), e.getType(), e.getTitle(), e.getMessage(), e.getActionUrl(), e.isRead(), e.getCreatedAt());
    }
}
