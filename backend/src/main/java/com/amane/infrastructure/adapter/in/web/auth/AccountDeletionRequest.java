package com.amane.infrastructure.adapter.in.web.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Matches OpenAPI schema AccountDeletionRequest (F-AUTH-004, RN-020).
 */
public record AccountDeletionRequest(
        @NotBlank(message = "Confirmation username is required")
        String confirmUsername
) {
}
