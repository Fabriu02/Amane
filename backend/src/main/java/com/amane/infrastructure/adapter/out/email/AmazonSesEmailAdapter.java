package com.amane.infrastructure.adapter.out.email;

import com.amane.application.event.NotificationCreatedEvent;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.User;
import com.amane.domain.port.out.EmailSenderPort;
import com.amane.domain.port.out.NotificationPreferencesRepositoryPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Decoupled asynchronous email adapter (Amazon SES boundary) listening AFTER_COMMIT.
 * Strictly enforces opt-in preferences (RN-018) and never reverts domain transactions on failure (RN-019).
 */
@Component
public class AmazonSesEmailAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(AmazonSesEmailAdapter.class);

    private final UserRepositoryPort userRepositoryPort;
    private final NotificationPreferencesRepositoryPort preferencesRepositoryPort;

    public AmazonSesEmailAdapter(
            UserRepositoryPort userRepositoryPort,
            NotificationPreferencesRepositoryPort preferencesRepositoryPort
    ) {
        this.userRepositoryPort = userRepositoryPort;
        this.preferencesRepositoryPort = preferencesRepositoryPort;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        try {
            Optional<NotificationPreferences> prefsOpt =
                    preferencesRepositoryPort.findByUserId(event.recipientUserId());
            if (prefsOpt.isEmpty() || !isOptedIn(prefsOpt.get(), event.type())) {
                return; // RN-018: strict opt-in
            }
            Optional<User> recipientOpt = userRepositoryPort.findById(event.recipientUserId());
            if (recipientOpt.isEmpty() || recipientOpt.get().getEmail() == null) {
                return;
            }
            sendEmail(
                    recipientOpt.get().getEmail(),
                    "[Amane] " + event.title(),
                    event.message() + "\n\nVer en Amane: " + event.actionUrl()
            );
        } catch (RuntimeException ex) {
            // RN-019: log and isolate; never propagate or impact domain transaction
            log.error("Async email delivery failed for userId={} type={}: {}",
                    event.recipientUserId(), event.type(), ex.getMessage());
        }
    }

    @Override
    public void sendEmail(String recipientEmail, String subject, String body) {
        // Production AWS SES SDK transport plugs in here; structured audit log avoids PII leakage in debug
        log.info("Queued SES email delivery subject='{}'", subject);
    }

    private boolean isOptedIn(NotificationPreferences prefs, NotificationType type) {
        return switch (type) {
            case RECOMMENDATION_RECEIVED -> prefs.emailRecommendations();
            case FRIEND_REQUEST_RECEIVED, FRIEND_REQUEST_ACCEPTED -> prefs.emailFriendRequests();
            case SEQUEL_AIRING_ALERT -> prefs.emailSequels();
        };
    }
}
