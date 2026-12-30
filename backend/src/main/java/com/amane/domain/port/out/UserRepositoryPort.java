package com.amane.domain.port.out;

import com.amane.domain.model.User;
import com.amane.domain.model.UserIdentity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for users and their linked OIDC identities (ADR-005).
 */
public interface UserRepositoryPort {

    Optional<User> findById(UUID id);

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByIdentity(String authProvider, String externalId);

    boolean existsByUsernameIgnoreCase(String username);

    User save(User user);

    UserIdentity saveIdentity(UserIdentity identity);

    Optional<UserIdentity> findIdentityByUserIdAndProvider(UUID userId, String authProvider);

    Optional<UserIdentity> findIdentity(String authProvider, String externalId);

    long countIdentitiesByUserId(UUID userId);

    void deleteIdentityByUserIdAndProvider(UUID userId, String authProvider);

    List<User> findPendingDeletionDueAtOrBefore(Instant cutoff);
}
