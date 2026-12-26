package com.amane.domain.port.in.auth;

import com.amane.domain.model.User;
import java.util.UUID;

/**
 * Completes onboarding by assigning a unique username and optional opt-in email preferences (F-AUTH-002, RN-016, RN-018).
 */
public interface CompleteOnboardingUseCase {

    User completeOnboarding(UUID userId, CompleteOnboardingCommand command);

    record CompleteOnboardingCommand(
            String username,
            Boolean emailRecommendations,
            Boolean emailFriendRequests,
            Boolean emailSequels
    ) {
    }
}
