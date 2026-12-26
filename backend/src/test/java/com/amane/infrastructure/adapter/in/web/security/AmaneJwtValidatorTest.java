package com.amane.infrastructure.adapter.in.web.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

class AmaneJwtValidatorTest {

    @Test
    void succeedsWhenAudienceAndEmailVerifiedAreValid() {
        AmaneJwtValidator validator = new AmaneJwtValidator("amane-api", true);
        Jwt jwt = buildJwt(List.of("amane-api"), true);

        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void failsWhenAudienceDoesNotMatch() {
        AmaneJwtValidator validator = new AmaneJwtValidator("amane-api", true);
        Jwt jwt = buildJwt(List.of("other-api"), true);

        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void failsWhenEmailNotVerified() {
        AmaneJwtValidator validator = new AmaneJwtValidator("", true);
        Jwt jwt = buildJwt(List.of("amane-api"), false);

        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertThat(result.hasErrors()).isTrue();
    }

    private Jwt buildJwt(List<String> audience, Boolean emailVerified) {
        return new Jwt(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                Map.of("alg", "RS256"),
                Map.of(
                        "sub", "user-123",
                        "aud", audience,
                        "email_verified", emailVerified
                )
        );
    }
}
