package com.amane.domain.port.in.social;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Manages silent unilateral user blocks (F-SOC-006, RN-031).
 */
public interface ManageUserBlockUseCase {

    void blockUser(UUID blockerId, String targetUsername);

    void unblockUser(UUID blockerId, UUID blockedUserId);

    List<BlockedUserView> listBlockedUsers(UUID blockerId);

    record BlockedUserView(
            UUID userId,
            String username,
            Instant blockedAt
    ) {
    }
}
