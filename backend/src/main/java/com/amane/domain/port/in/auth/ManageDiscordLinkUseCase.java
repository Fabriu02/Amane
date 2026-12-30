package com.amane.domain.port.in.auth;

import java.time.Instant;
import java.util.UUID;

/**
 * Use case port for Discord account linking, unlinking and bot M2M user resolution
 * (F-BOT-001, F-BOT-003, RN-014, RN-015, RN-031, ADR-010).
 */
public interface ManageDiscordLinkUseCase {

    DiscordLinkStatus getDiscordLinkStatus(UUID userId);

    IssuedDiscordLinkToken generateLinkToken(UUID userId);

    RedeemedDiscordLink redeemLinkToken(String code, String discordUserId);

    void unlinkDiscordAccount(UUID userId);

    String resolveLinkedUsername(UUID requesterUserId, String targetDiscordUserId);

    record DiscordLinkStatus(boolean linked, String discordUserId, Instant linkedAt) {
    }

    record IssuedDiscordLinkToken(String code, Instant expiresAt, int ttlSeconds) {
    }

    record RedeemedDiscordLink(UUID userId, String username, String discordUserId, Instant linkedAt) {
    }
}
