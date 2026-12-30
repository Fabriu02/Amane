package com.amane.application.service;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.DiscordLinkToken;
import com.amane.domain.model.User;
import com.amane.domain.model.UserIdentity;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.DiscordLinkTokenRepositoryPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for Discord account linking, unlinking and anti-blocking M2M resolution
 * (F-BOT-001, F-BOT-003, RN-014, RN-015, RN-031, ADR-010).
 */
@Service
public class DiscordLinkService implements ManageDiscordLinkUseCase {

    public static final String DISCORD_PROVIDER = "discord";
    public static final int LINK_TOKEN_TTL_SECONDS = 600;
    public static final Pattern SNOWFLAKE_PATTERN = Pattern.compile("^[0-9]{17,20}$");
    public static final Pattern CODE_PATTERN = Pattern.compile("^AMN-[A-Z0-9]{6,10}$");

    private static final String CODE_PREFIX = "AMN-";
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_RANDOM_LENGTH = 8;

    private final UserRepositoryPort userRepositoryPort;
    private final DiscordLinkTokenRepositoryPort discordLinkTokenRepositoryPort;
    private final SocialRelationLookupPort socialRelationLookupPort;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;
    private final SecureRandom secureRandom = new SecureRandom();

    public DiscordLinkService(
            UserRepositoryPort userRepositoryPort,
            DiscordLinkTokenRepositoryPort discordLinkTokenRepositoryPort,
            SocialRelationLookupPort socialRelationLookupPort,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort
    ) {
        this.userRepositoryPort = userRepositoryPort;
        this.discordLinkTokenRepositoryPort = discordLinkTokenRepositoryPort;
        this.socialRelationLookupPort = socialRelationLookupPort;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
    }

    @Override
    @Transactional(readOnly = true)
    public DiscordLinkStatus getDiscordLinkStatus(UUID userId) {
        return userRepositoryPort.findIdentityByUserIdAndProvider(userId, DISCORD_PROVIDER)
                .map(identity -> new DiscordLinkStatus(true, identity.externalId(), identity.linkedAt()))
                .orElseGet(() -> new DiscordLinkStatus(false, null, null));
    }

    @Override
    @Transactional
    public IssuedDiscordLinkToken generateLinkToken(UUID userId) {
        User user = loadUserOrThrow(userId);
        requireActive(user);

        Instant now = clockPort.nowUtc();
        discordLinkTokenRepositoryPort.consumeActiveTokensByUserId(userId, now);

        String code = generateCode();
        Instant expiresAt = now.plusSeconds(LINK_TOKEN_TTL_SECONDS);
        DiscordLinkToken token = new DiscordLinkToken(
                idGeneratorPort.nextId(),
                userId,
                sha256Hex(code.toUpperCase(Locale.ROOT)),
                expiresAt,
                null,
                now
        );
        discordLinkTokenRepositoryPort.save(token);
        return new IssuedDiscordLinkToken(code, expiresAt, LINK_TOKEN_TTL_SECONDS);
    }

    @Override
    @Transactional
    public RedeemedDiscordLink redeemLinkToken(String code, String discordUserId) {
        String normalizedCode = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!CODE_PATTERN.matcher(normalizedCode).matches()) {
            throw new DomainRuleViolationException(
                    "INVALID_OR_EXPIRED_LINK_CODE",
                    "The Discord link code is invalid, expired, or already used."
            );
        }
        String normalizedDiscordId = discordUserId == null ? "" : discordUserId.trim();
        if (!SNOWFLAKE_PATTERN.matcher(normalizedDiscordId).matches()) {
            throw new DomainRuleViolationException(
                    "INVALID_DISCORD_USER_ID",
                    "Discord user ID must be a numeric snowflake between 17 and 20 digits."
            );
        }

        Instant now = clockPort.nowUtc();
        DiscordLinkToken token = discordLinkTokenRepositoryPort.findByTokenHash(sha256Hex(normalizedCode))
                .orElseThrow(this::invalidOrExpiredCode);
        if (!token.isRedeemableAt(now)) {
            throw invalidOrExpiredCode();
        }

        User user = loadUserOrThrow(token.userId());
        requireActive(user);

        Optional<UserIdentity> existingIdentity =
                userRepositoryPort.findIdentity(DISCORD_PROVIDER, normalizedDiscordId);
        Instant linkedAt;
        if (existingIdentity.isPresent()) {
            UserIdentity identity = existingIdentity.get();
            if (!identity.userId().equals(user.getId())) {
                throw new ConflictException(
                        "DISCORD_IDENTITY_ALREADY_LINKED",
                        "This Discord account is already linked to another Amane user."
                );
            }
            linkedAt = identity.linkedAt();
        } else {
            userRepositoryPort.deleteIdentityByUserIdAndProvider(user.getId(), DISCORD_PROVIDER);
            UserIdentity saved = userRepositoryPort.saveIdentity(new UserIdentity(
                    idGeneratorPort.nextId(),
                    user.getId(),
                    DISCORD_PROVIDER,
                    normalizedDiscordId,
                    now
            ));
            linkedAt = saved.linkedAt();
        }

        discordLinkTokenRepositoryPort.save(token.markConsumed(now));
        return new RedeemedDiscordLink(
                user.getId(),
                user.getUsername(),
                normalizedDiscordId,
                linkedAt
        );
    }

    @Override
    @Transactional
    public void unlinkDiscordAccount(UUID userId) {
        userRepositoryPort.findIdentityByUserIdAndProvider(userId, DISCORD_PROVIDER)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "DISCORD_LINK_NOT_FOUND",
                        "No Discord account is linked to this profile."
                ));
        if (userRepositoryPort.countIdentitiesByUserId(userId) <= 1) {
            throw new DomainRuleViolationException(
                    "CANNOT_UNLINK_LAST_IDENTITY",
                    "Cannot unlink Discord because it is your only sign-in method."
            );
        }
        userRepositoryPort.deleteIdentityByUserIdAndProvider(userId, DISCORD_PROVIDER);
        discordLinkTokenRepositoryPort.consumeActiveTokensByUserId(userId, clockPort.nowUtc());
    }

    @Override
    @Transactional(readOnly = true)
    public String resolveLinkedUsername(UUID requesterUserId, String targetDiscordUserId) {
        User target = userRepositoryPort.findByIdentity(DISCORD_PROVIDER, targetDiscordUserId)
                .orElseThrow(this::userNotFound);
        if (target.getAccountStatus() != AccountStatus.ACTIVE
                || socialRelationLookupPort.isBlockedInEitherDirection(requesterUserId, target.getId())) {
            throw userNotFound();
        }
        return target.getUsername();
    }

    private User loadUserOrThrow(UUID userId) {
        return userRepositoryPort.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "USER_NOT_FOUND",
                        "User not found: " + userId
                ));
    }

    private void requireActive(User user) {
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new AccessDeniedDomainException(
                    "ACCOUNT_NOT_ACTIVE",
                    "Only active accounts can manage Discord links."
            );
        }
    }

    private DomainRuleViolationException invalidOrExpiredCode() {
        return new DomainRuleViolationException(
                "INVALID_OR_EXPIRED_LINK_CODE",
                "The Discord link code is invalid, expired, or already used."
        );
    }

    private ResourceNotFoundException userNotFound() {
        return new ResourceNotFoundException("USER_NOT_FOUND", "User not found.");
    }

    private String generateCode() {
        StringBuilder builder = new StringBuilder(CODE_PREFIX);
        for (int i = 0; i < CODE_RANDOM_LENGTH; i++) {
            builder.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
        }
        return builder.toString();
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available.", ex);
        }
    }
}
