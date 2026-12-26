package com.amane.infrastructure.adapter.in.web.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Matches OpenAPI schema CompleteOnboardingRequest (F-AUTH-002, RN-016, RN-018).
 */
public record CompleteOnboardingRequest(
        @NotBlank(message = "Username is required")
        @Pattern(regexp = "^[a-zA-Z0-9]{3,20}$", message = "Username must be 3 to 20 alphanumeric characters")
        String username,
        NotificationPreferencesPayload emailPreferences
) {
    public record NotificationPreferencesPayload(
            boolean emailRecommendations,
            boolean emailFriendRequests,
            boolean emailSequels
    ) {
    }
}
