package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.application.event.NotificationCreatedEvent;
import com.amane.domain.model.Notification;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.User;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.NotificationPreferencesRepositoryPort;
import com.amane.domain.port.out.NotificationRepositoryPort;
import com.amane.domain.port.out.NotificationRepositoryPort.NotificationPage;
import com.amane.domain.port.out.UserRepositoryPort;
import com.amane.infrastructure.adapter.out.email.AmazonSesEmailAdapter;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class NotificationAndEmailTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Test
    void notificationServicePersistsInAppPublishesEventAndManagesPreferences() {
        NotificationRepositoryPort notifRepo = mock(NotificationRepositoryPort.class);
        NotificationPreferencesRepositoryPort prefsRepo = mock(NotificationPreferencesRepositoryPort.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        ClockPort clock = () -> NOW;

        NotificationService service = new NotificationService(notifRepo, prefsRepo, UUID::randomUUID, clock, publisher);

        UUID userId = UUID.randomUUID();
        when(notifRepo.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        Notification created = service.notifyUser(
                userId, NotificationType.RECOMMENDATION_RECEIVED, "Title", "Message", "/buzon"
        );
        verify(publisher).publishEvent(any(NotificationCreatedEvent.class));

        when(notifRepo.findByUserId(userId, false, 0, 20)).thenReturn(new NotificationPage(List.of(created), 1, 1));
        when(notifRepo.countUnread(userId)).thenReturn(1L);
        assertThat(service.listNotifications(userId, false, 0, 20).unreadCount()).isEqualTo(1L);

        when(notifRepo.findByIdAndUserId(created.getId(), userId)).thenReturn(Optional.of(created));
        service.markAsRead(userId, created.getId());
        assertThat(created.isRead()).isTrue();

        when(prefsRepo.findByUserId(userId)).thenReturn(Optional.empty());
        assertThat(service.getPreferences(userId).emailRecommendations()).isFalse();

        when(prefsRepo.save(any(NotificationPreferences.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.updatePreferences(userId, true, false, true).emailSequels()).isTrue();
    }

    @Test
    void amazonSesAdapterRespectsStrictOptInAndIsolatesDeliveryFailures() {
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        NotificationPreferencesRepositoryPort prefsRepo = mock(NotificationPreferencesRepositoryPort.class);
        AmazonSesEmailAdapter adapter = spy(new AmazonSesEmailAdapter(userRepo, prefsRepo));

        UUID userId = UUID.randomUUID();
        User user = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        user.completeOnboarding("Sakura01");
        when(userRepo.findById(userId)).thenReturn(Optional.of(user));

        NotificationCreatedEvent event = new NotificationCreatedEvent(
                userId, NotificationType.RECOMMENDATION_RECEIVED, "Rec", "Watch Frieren", "/buzon"
        );

        // Opt-out (false) -> never sends email (RN-018)
        when(prefsRepo.findByUserId(userId)).thenReturn(Optional.of(NotificationPreferences.defaultOptOut(userId, NOW)));
        adapter.onNotificationCreated(event);
        verify(adapter, never()).sendEmail(any(), any(), any());

        // Opt-in (true) -> sends email
        when(prefsRepo.findByUserId(userId))
                .thenReturn(Optional.of(new NotificationPreferences(userId, true, false, false, NOW)));
        adapter.onNotificationCreated(event);
        verify(adapter).sendEmail(any(), any(), any());

        // Failure isolated (RN-019) -> does not throw
        doThrow(new RuntimeException("SES down")).when(adapter).sendEmail(any(), any(), any());
        adapter.onNotificationCreated(event);
    }
}
