package com.amane.domain.port.in.auth;

import com.amane.domain.model.User;
import java.util.UUID;

/**
 * Manages logical account deletion with 30-day grace period and reactivation (F-AUTH-004..005, RN-020..021).
 */
public interface ManageAccountDeletionUseCase {

    User requestDeletion(UUID userId, String confirmUsername);

    User reactivateAccount(UUID userId);
}
