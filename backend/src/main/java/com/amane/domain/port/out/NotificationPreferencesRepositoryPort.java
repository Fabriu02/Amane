package com.amane.domain.port.out;

import com.amane.domain.model.NotificationPreferences;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for user opt-in email notification preferences (RN-018, ADR-005).
 */
public interface NotificationPreferencesRepositoryPort {

    Optional<NotificationPreferences> findByUserId(UUID userId);

    NotificationPreferences save(NotificationPreferences preferences);
}
