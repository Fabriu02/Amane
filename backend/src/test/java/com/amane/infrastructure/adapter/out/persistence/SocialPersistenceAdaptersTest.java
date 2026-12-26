package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.Friendship;
import com.amane.domain.model.FriendshipFilter;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.Notification;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.Recommendation;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.UserBlock;
import com.amane.infrastructure.adapter.out.persistence.entity.FriendshipJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.NotificationJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.RecommendationJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.UserBlockJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.FriendshipJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.NotificationJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.RecommendationJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.UserBlockJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class SocialPersistenceAdaptersTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Test
    void friendshipAndBlockAdapterDelegatesAllOperations() {
        FriendshipJpaRepository friendshipRepo = mock(FriendshipJpaRepository.class);
        UserBlockJpaRepository blockRepo = mock(UserBlockJpaRepository.class);
        EntityManager em = mock(EntityManager.class);
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(em.createNativeQuery(anyString(), any(Class.class))).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(1L);
        when(query.executeUpdate()).thenReturn(1);

        FriendshipBlockPersistenceAdapter adapter = new FriendshipBlockPersistenceAdapter(friendshipRepo, blockRepo, em);

        UUID fId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        FriendshipJpaEntity fEntity = new FriendshipJpaEntity(fId, a, b, FriendshipStatus.PENDING, NOW, null);
        when(friendshipRepo.findById(fId)).thenReturn(Optional.of(fEntity));
        when(friendshipRepo.save(any())).thenReturn(fEntity);
        when(friendshipRepo.findByAddresseeIdAndStatusOrderByCreatedAtDesc(b, FriendshipStatus.PENDING, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(fEntity)));
        when(friendshipRepo.findByRequesterIdAndStatusOrderByCreatedAtDesc(a, FriendshipStatus.PENDING, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(fEntity)));
        when(query.getResultList()).thenReturn(List.of(fEntity));

        assertThat(adapter.findById(fId)).isPresent();
        assertThat(adapter.existsActiveBetween(a, b)).isTrue();
        assertThat(adapter.existsRecentCooldown(a, b, NOW)).isTrue();
        assertThat(adapter.save(Friendship.createPending(fId, a, b, NOW)).getId()).isEqualTo(fId);
        assertThat(adapter.findByUser(b, FriendshipFilter.PENDING_INCOMING, 0, 20).content()).hasSize(1);
        assertThat(adapter.findByUser(a, FriendshipFilter.PENDING_OUTGOING, 0, 20).content()).hasSize(1);
        assertThat(adapter.findByUser(a, FriendshipFilter.ACCEPTED, 0, 20).content()).hasSize(1);
        adapter.deleteById(fId);
        adapter.deleteAllBetween(a, b);

        UUID blkId = UUID.randomUUID();
        UserBlockJpaEntity bEntity = new UserBlockJpaEntity(blkId, a, b, NOW);
        when(blockRepo.save(any())).thenReturn(bEntity);
        when(blockRepo.findByBlockerIdOrderByCreatedAtDesc(a)).thenReturn(List.of(bEntity));
        assertThat(adapter.save(new UserBlock(blkId, a, b, NOW)).id()).isEqualTo(blkId);
        assertThat(adapter.findByBlockerId(a)).hasSize(1);
        adapter.deleteByBlockerAndBlocked(a, b);
        verify(blockRepo).deleteByBlockerIdAndBlockedId(a, b);
    }

    @Test
    void recommendationAndNotificationAdapterDelegatesAllOperations() {
        RecommendationJpaRepository recRepo = mock(RecommendationJpaRepository.class);
        NotificationJpaRepository notifRepo = mock(NotificationJpaRepository.class);
        EntityManager em = mock(EntityManager.class);
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.executeUpdate()).thenReturn(1);

        RecommendationNotificationPersistenceAdapter adapter =
                new RecommendationNotificationPersistenceAdapter(recRepo, notifRepo, em);

        UUID rId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID anime = UUID.randomUUID();
        RecommendationJpaEntity rEntity = new RecommendationJpaEntity(
                rId, a, b, anime, "Must watch anime!", RecommendationStatus.PENDING, NOW, null
        );
        when(recRepo.findById(rId)).thenReturn(Optional.of(rEntity));
        when(recRepo.save(any())).thenReturn(rEntity);
        when(recRepo.findByRecipientIdOrderBySentAtDesc(b, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(rEntity)));
        when(recRepo.findBySenderIdAndStatusOrderBySentAtDesc(a, RecommendationStatus.PENDING, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(rEntity)));

        assertThat(adapter.findById(rId)).isPresent();
        assertThat(adapter.save(Recommendation.createPending(rId, a, b, anime, "Must watch anime!", NOW)).getId())
                .isEqualTo(rId);
        assertThat(adapter.findInbox(b, RecommendationDirection.RECEIVED, null, 0, 20).content()).hasSize(1);
        assertThat(adapter.findInbox(a, RecommendationDirection.SENT, RecommendationStatus.PENDING, 0, 20).content()).hasSize(1);
        adapter.deletePendingBetween(a, b);

        UUID nId = UUID.randomUUID();
        NotificationJpaEntity nEntity = new NotificationJpaEntity(
                nId, b, NotificationType.RECOMMENDATION_RECEIVED, "Title", "Body", "/buzon", false, NOW
        );
        when(notifRepo.save(any())).thenReturn(nEntity);
        when(notifRepo.findByIdAndUserId(nId, b)).thenReturn(Optional.of(nEntity));
        when(notifRepo.findByUserIdOrderByCreatedAtDesc(b, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(nEntity)));
        when(notifRepo.findByUserIdAndReadFalseOrderByCreatedAtDesc(b, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(nEntity)));

        assertThat(adapter.save(Notification.createUnread(nId, b, NotificationType.RECOMMENDATION_RECEIVED, "Title", "Body", "/buzon", NOW)).getId())
                .isEqualTo(nId);
        assertThat(adapter.findByIdAndUserId(nId, b)).isPresent();
        assertThat(adapter.findByUserId(b, false, 0, 20).content()).hasSize(1);
        assertThat(adapter.findByUserId(b, true, 0, 20).content()).hasSize(1);
    }
}
