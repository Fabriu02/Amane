package com.amane.infrastructure.adapter.in.web.security;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Validates OIDC JWT audience (aud) and verified email claim (email_verified = true) (RN-014, RN-015, ADR-007).
 */
public class AmaneJwtValidator implements OAuth2TokenValidator<Jwt> {

    private final String expectedAudience;
    private final boolean requireEmailVerified;

    public AmaneJwtValidator(String expectedAudience, boolean requireEmailVerified) {
        this.expectedAudience = expectedAudience == null ? "" : expectedAudience.trim();
        this.requireEmailVerified = requireEmailVerified;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        if (!expectedAudience.isEmpty()) {
            List<String> audiences = jwt.getAudience();
            if (audiences == null || !audiences.contains(expectedAudience)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token",
                        "JWT audience does not contain expected audience.",
                        null
                ));
            }
        }
        if (requireEmailVerified && !DiscordBotJwtSupport.isDiscordBotToken(jwt)) {
            Boolean emailVerified = jwt.getClaimAsBoolean("email_verified");
            if (!Boolean.TRUE.equals(emailVerified)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token",
                        "Email address must be verified by the identity provider (RN-014).",
                        null
                ));
            }
        }
        return OAuth2TokenValidatorResult.success();
    }
}
