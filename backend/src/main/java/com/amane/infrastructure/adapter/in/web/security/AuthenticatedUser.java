package com.amane.infrastructure.adapter.in.web.security;

import com.amane.domain.model.AccountStatus;
import java.util.UUID;

/**
 * Resolved authenticated Amane user attached to the HTTP request by AccountStatusFilter.
 */
public record AuthenticatedUser(
        UUID userId,
        String username,
        AccountStatus accountStatus
) {
    public static final String REQUEST_ATTRIBUTE = "amane.authenticatedUser";
}
