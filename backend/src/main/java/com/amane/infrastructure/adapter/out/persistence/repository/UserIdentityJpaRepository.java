package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.infrastructure.adapter.out.persistence.entity.UserIdentityJpaEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserIdentityJpaRepository extends JpaRepository<UserIdentityJpaEntity, UUID> {

    Optional<UserIdentityJpaEntity> findByAuthProviderAndExternalId(String authProvider, String externalId);

    Optional<UserIdentityJpaEntity> findByUserIdAndAuthProvider(UUID userId, String authProvider);

    long countByUserId(UUID userId);

    void deleteByUserIdAndAuthProvider(UUID userId, String authProvider);
}
