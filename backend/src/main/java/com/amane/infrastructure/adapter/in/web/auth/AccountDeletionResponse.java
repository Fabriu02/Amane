package com.amane.infrastructure.adapter.in.web.auth;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.User;
import java.time.Instant;

/**
 * Matches OpenAPI schema AccountDeletionResponse (F-AUTH-004, RN-020).
 */
public record AccountDeletionResponse(
        AccountStatus accountStatus,
        Instant scheduledDeletionAt
) {
    public static AccountDeletionResponse from(User user) {
        return new AccountDeletionResponse(user.getAccountStatus(), user.getScheduledDeletionAt());
    }
}
