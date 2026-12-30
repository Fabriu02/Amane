package com.amane.infrastructure.adapter.in.web.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.UUID;

/**
 * Request/response payloads for Discord account linking endpoints (openapi.yaml v1.3.0, ADR-010).
 */
public final class DiscordIntegrationDtos {

    private DiscordIntegrationDtos() {
    }

    public record DiscordLinkStatusResponse(
            boolean linked,
            String discordUserId,
            Instant linkedAt
    ) {
    }

    public record DiscordLinkTokenResponse(
            String code,
            Instant expiresAt,
            int ttlSeconds
    ) {
    }

    public record RedeemDiscordLinkRequest(
            @NotBlank
            @Pattern(regexp = "^(?i)AMN-[A-Z0-9]{6,10}$")
            String code,
            @NotBlank
            @Pattern(regexp = "^[0-9]{17,20}$")
            String discordUserId
    ) {
    }

    public record DiscordLinkRedeemResponse(
            UUID userId,
            String username,
            String discordUserId,
            Instant linkedAt
    ) {
    }

    public record DiscordResolvedUserResponse(String username) {
    }
}
