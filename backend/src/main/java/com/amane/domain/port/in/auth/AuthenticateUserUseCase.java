package com.amane.domain.port.in.auth;

import com.amane.domain.model.User;
import java.util.Optional;
import java.util.UUID;

/**
 * Resolves or provisions a user account from a validated OIDC identity (F-AUTH-001, RN-014, RN-016).
 */
public interface AuthenticateUserUseCase {

    User authenticateOrProvision(String authProvider, String externalId, String email);

    User getUserById(UUID userId);

    Optional<User> findUserByIdentity(String authProvider, String externalId);
}
