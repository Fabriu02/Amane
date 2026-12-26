package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.domain.model.AccountStatus;
import com.amane.infrastructure.adapter.out.persistence.entity.UserJpaEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserJpaRepository extends JpaRepository<UserJpaEntity, UUID> {

    boolean existsByUsernameIgnoreCase(String username);

    Optional<UserJpaEntity> findByUsernameIgnoreCase(String username);

    List<UserJpaEntity> findByAccountStatusAndScheduledDeletionAtLessThanEqual(
            AccountStatus accountStatus,
            Instant cutoff
    );
}
