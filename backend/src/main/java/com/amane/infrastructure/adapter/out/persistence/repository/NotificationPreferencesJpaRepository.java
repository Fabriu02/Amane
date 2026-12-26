package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.infrastructure.adapter.out.persistence.entity.NotificationPreferencesJpaEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferencesJpaRepository
        extends JpaRepository<NotificationPreferencesJpaEntity, UUID> {
}
