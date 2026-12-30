package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.DiscordLinkToken;
import com.amane.domain.model.User;
import com.amane.domain.model.UserIdentity;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.DiscordLinkStatus;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.IssuedDiscordLinkToken;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.RedeemedDiscordLink;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.DiscordLinkTokenRepositoryPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DiscordLinkServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final String SNOWFLAKE = "123456789012345678";
    private static final String CODE = "AMN-ABCDEFGH";

    private UserRepositoryPort userRepositoryPort;
    private DiscordLinkTokenRepositoryPort tokenRepositoryPort;
    private SocialRelationLookupPort socialRelationLookupPort;
    private IdGeneratorPort idGeneratorPort;
    private DiscordLinkService service;

    @BeforeEach
    void setUp() {
        userRepositoryPort = mock(UserRepositoryPort.class);
        tokenRepositoryPort = mock(DiscordLinkTokenRepositoryPort.class);
        socialRelationLookupPort = mock(SocialRelationLookupPort.class);
        idGeneratorPort = mock(IdGeneratorPort.class);
        ClockPort clockPort = () -> NOW;
        service = new DiscordLinkService(
                userRepositoryPort,
                tokenRepositoryPort,
                socialRelationLookupPort,
                idGeneratorPort,
                clockPort
        );
    }

    @Test
    void getStatusReturnsLinkedIdentityOrNotLinked() {
        UUID userId = UUID.randomUUID();
        when(userRepositoryPort.findIdentityByUserIdAndProvider(userId, "discord"))
                .thenReturn(Optional.of(new UserIdentity(
                        UUID.randomUUID(), userId, "discord", SNOWFLAKE, NOW.minusSeconds(60))));

        DiscordLinkStatus linked = service.getDiscordLinkStatus(userId);
        assertThat(linked.linked()).isTrue();
        assertThat(linked.discordUserId()).isEqualTo(SNOWFLAKE);
        assertThat(linked.linkedAt()).isEqualTo(NOW.minusSeconds(60));

        when(userRepositoryPort.findIdentityByUserIdAndProvider(userId, "discord"))
                .thenReturn(Optional.empty());
        DiscordLinkStatus notLinked = service.getDiscordLinkStatus(userId);
        assertThat(notLinked.linked()).isFalse();
        assertThat(notLinked.discordUserId()).isNull();
        assertThat(notLinked.linkedAt()).isNull();
    }

    @Test
    void generateLinkTokenPersistsHashAndInvalidatesPreviousTokens() {
        UUID userId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        User active = activeUser(userId);
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(active));
        when(idGeneratorPort.nextId()).thenReturn(tokenId);
        when(tokenRepositoryPort.save(any(DiscordLinkToken.class))).thenAnswer(inv -> inv.getArgument(0));

        IssuedDiscordLinkToken issued = service.generateLinkToken(userId);

        assertThat(issued.code()).matches("^AMN-[A-Z0-9]{8}$");
        assertThat(issued.expiresAt()).isEqualTo(NOW.plusSeconds(600));
        assertThat(issued.ttlSeconds()).isEqualTo(600);
        verify(tokenRepositoryPort).consumeActiveTokensByUserId(userId, NOW);

        ArgumentCaptor<DiscordLinkToken> captor = ArgumentCaptor.forClass(DiscordLinkToken.class);
        verify(tokenRepositoryPort).save(captor.capture());
        DiscordLinkToken saved = captor.getValue();
        assertThat(saved.id()).isEqualTo(tokenId);
        assertThat(saved.userId()).isEqualTo(userId);
        assertThat(saved.tokenHash()).hasSize(64).isEqualTo(sha256Hex(issued.code()));
        assertThat(saved.consumedAt()).isNull();
        assertThat(saved.createdAt()).isEqualTo(NOW);
    }

    @Test
    void generateLinkTokenRejectsNonActiveOrMissingUser() {
        UUID userId = UUID.randomUUID();
        User pending = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.generateLinkToken(userId))
                .isInstanceOf(AccessDeniedDomainException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCOUNT_NOT_ACTIVE");

        UUID missing = UUID.randomUUID();
        when(userRepositoryPort.findById(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.generateLinkToken(missing))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");
    }

    @Test
    void redeemLinksIdentityConsumesTokenAndReturnsUser() {
        UUID userId = UUID.randomUUID();
        UUID identityId = UUID.randomUUID();
        User active = activeUser(userId);
        DiscordLinkToken token = token(userId, CODE);

        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.of(token));
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(active));
        when(userRepositoryPort.findIdentity("discord", SNOWFLAKE)).thenReturn(Optional.empty());
        when(idGeneratorPort.nextId()).thenReturn(identityId);
        when(userRepositoryPort.saveIdentity(any(UserIdentity.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(tokenRepositoryPort.save(any(DiscordLinkToken.class))).thenAnswer(inv -> inv.getArgument(0));

        RedeemedDiscordLink result = service.redeemLinkToken("  amn-abcdefgh ", SNOWFLAKE);

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.username()).isEqualTo("Sakura01");
        assertThat(result.discordUserId()).isEqualTo(SNOWFLAKE);
        assertThat(result.linkedAt()).isEqualTo(NOW);

        verify(userRepositoryPort).deleteIdentityByUserIdAndProvider(userId, "discord");
        ArgumentCaptor<UserIdentity> identityCaptor = ArgumentCaptor.forClass(UserIdentity.class);
        verify(userRepositoryPort).saveIdentity(identityCaptor.capture());
        assertThat(identityCaptor.getValue().id()).isEqualTo(identityId);
        assertThat(identityCaptor.getValue().authProvider()).isEqualTo("discord");
        assertThat(identityCaptor.getValue().externalId()).isEqualTo(SNOWFLAKE);

        ArgumentCaptor<DiscordLinkToken> tokenCaptor = ArgumentCaptor.forClass(DiscordLinkToken.class);
        verify(tokenRepositoryPort).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().consumedAt()).isEqualTo(NOW);
        assertThat(tokenCaptor.getValue().isRedeemableAt(NOW)).isFalse();
    }

    @Test
    void redeemWhenSameDiscordIdentityAlreadyLinkedToSameUserKeepsLinkedAt() {
        UUID userId = UUID.randomUUID();
        User active = activeUser(userId);
        DiscordLinkToken token = token(userId, CODE);
        Instant linkedAt = NOW.minusSeconds(3600);

        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.of(token));
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(active));
        when(userRepositoryPort.findIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(new UserIdentity(
                        UUID.randomUUID(), userId, "discord", SNOWFLAKE, linkedAt)));
        when(tokenRepositoryPort.save(any(DiscordLinkToken.class))).thenAnswer(inv -> inv.getArgument(0));

        RedeemedDiscordLink result = service.redeemLinkToken(CODE, SNOWFLAKE);

        assertThat(result.linkedAt()).isEqualTo(linkedAt);
        verify(userRepositoryPort, never()).saveIdentity(any());
        verify(userRepositoryPort, never()).deleteIdentityByUserIdAndProvider(any(), any());
    }

    @Test
    void redeemRejectsDiscordIdentityAlreadyLinkedToAnotherUser() {
        UUID userId = UUID.randomUUID();
        User active = activeUser(userId);
        DiscordLinkToken token = token(userId, CODE);

        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.of(token));
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(active));
        when(userRepositoryPort.findIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(new UserIdentity(
                        UUID.randomUUID(), UUID.randomUUID(), "discord", SNOWFLAKE, NOW)));

        assertThatThrownBy(() -> service.redeemLinkToken(CODE, SNOWFLAKE))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", "DISCORD_IDENTITY_ALREADY_LINKED");
        verify(tokenRepositoryPort, never()).save(any());
    }

    @Test
    void redeemRejectsInvalidFormatMissingExpiredOrConsumedCodes() {
        assertThatThrownBy(() -> service.redeemLinkToken(null, SNOWFLAKE))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_OR_EXPIRED_LINK_CODE");
        assertThatThrownBy(() -> service.redeemLinkToken("BAD-CODE", SNOWFLAKE))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_OR_EXPIRED_LINK_CODE");
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, "not-a-snowflake"))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_DISCORD_USER_ID");
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, null))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_DISCORD_USER_ID");

        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, SNOWFLAKE))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_OR_EXPIRED_LINK_CODE");

        UUID userId = UUID.randomUUID();
        DiscordLinkToken expired = new DiscordLinkToken(
                UUID.randomUUID(), userId, sha256Hex(CODE), NOW.minusSeconds(1), null, NOW.minusSeconds(601));
        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, SNOWFLAKE))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_OR_EXPIRED_LINK_CODE");

        DiscordLinkToken consumed = new DiscordLinkToken(
                UUID.randomUUID(), userId, sha256Hex(CODE), NOW.plusSeconds(600), NOW.minusSeconds(1), NOW);
        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.of(consumed));
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, SNOWFLAKE))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_OR_EXPIRED_LINK_CODE");
    }

    @Test
    void redeemRejectsNonActiveOwnerAndMissingOwner() {
        UUID userId = UUID.randomUUID();
        DiscordLinkToken token = token(userId, CODE);
        User pending = User.createPendingOnboarding(userId, "sakura@example.com", NOW);

        when(tokenRepositoryPort.findByTokenHash(sha256Hex(CODE))).thenReturn(Optional.of(token));
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, SNOWFLAKE))
                .isInstanceOf(AccessDeniedDomainException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCOUNT_NOT_ACTIVE");

        when(userRepositoryPort.findById(userId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.redeemLinkToken(CODE, SNOWFLAKE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");
    }

    @Test
    void unlinkRemovesDiscordIdentityAndConsumesPendingTokens() {
        UUID userId = UUID.randomUUID();
        when(userRepositoryPort.findIdentityByUserIdAndProvider(userId, "discord"))
                .thenReturn(Optional.of(new UserIdentity(
                        UUID.randomUUID(), userId, "discord", SNOWFLAKE, NOW)));
        when(userRepositoryPort.countIdentitiesByUserId(userId)).thenReturn(2L);

        service.unlinkDiscordAccount(userId);

        verify(userRepositoryPort).deleteIdentityByUserIdAndProvider(userId, "discord");
        verify(tokenRepositoryPort).consumeActiveTokensByUserId(userId, NOW);
    }

    @Test
    void unlinkRejectsUnlinkedProfileAndLastIdentity() {
        UUID userId = UUID.randomUUID();
        when(userRepositoryPort.findIdentityByUserIdAndProvider(userId, "discord"))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.unlinkDiscordAccount(userId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "DISCORD_LINK_NOT_FOUND");

        when(userRepositoryPort.findIdentityByUserIdAndProvider(userId, "discord"))
                .thenReturn(Optional.of(new UserIdentity(
                        UUID.randomUUID(), userId, "discord", SNOWFLAKE, NOW)));
        when(userRepositoryPort.countIdentitiesByUserId(userId)).thenReturn(1L);
        assertThatThrownBy(() -> service.unlinkDiscordAccount(userId))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "CANNOT_UNLINK_LAST_IDENTITY");

        verify(userRepositoryPort, never()).deleteIdentityByUserIdAndProvider(eq(userId), eq("discord"));
    }

    @Test
    void resolveLinkedUsernameHonorsPrivacyAndActiveStatus() {
        UUID requesterId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        User active = activeUser(targetId);
        when(userRepositoryPort.findByIdentity("discord", SNOWFLAKE)).thenReturn(Optional.of(active));
        when(socialRelationLookupPort.isBlockedInEitherDirection(requesterId, targetId)).thenReturn(false);

        assertThat(service.resolveLinkedUsername(requesterId, SNOWFLAKE)).isEqualTo("Sakura01");

        when(socialRelationLookupPort.isBlockedInEitherDirection(requesterId, targetId)).thenReturn(true);
        assertThatThrownBy(() -> service.resolveLinkedUsername(requesterId, SNOWFLAKE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");

        User deleted = activeUser(targetId);
        deleted.requestDeletion("Sakura01", NOW);
        deleted.anonymizeForGdpr();
        assertThat(deleted.getAccountStatus()).isEqualTo(AccountStatus.DELETED);
        when(userRepositoryPort.findByIdentity("discord", SNOWFLAKE)).thenReturn(Optional.of(deleted));
        assertThatThrownBy(() -> service.resolveLinkedUsername(requesterId, SNOWFLAKE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");

        when(userRepositoryPort.findByIdentity("discord", SNOWFLAKE)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.resolveLinkedUsername(requesterId, SNOWFLAKE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");
    }

    @Test
    void discordLinkTokenRedeemabilityAndConsumption() {
        DiscordLinkToken token = new DiscordLinkToken(
                UUID.randomUUID(), UUID.randomUUID(), sha256Hex(CODE),
                NOW.plusSeconds(60), null, NOW);
        assertThat(token.isRedeemableAt(NOW)).isTrue();
        assertThat(token.isRedeemableAt(NOW.plusSeconds(60))).isFalse();

        DiscordLinkToken consumed = token.markConsumed(NOW);
        assertThat(consumed.consumedAt()).isEqualTo(NOW);
        assertThat(consumed.isRedeemableAt(NOW)).isFalse();
    }

    private User activeUser(UUID userId) {
        User user = User.createPendingOnboarding(userId, "sakura@example.com", NOW.minusSeconds(86400));
        user.completeOnboarding("Sakura01");
        return user;
    }

    private DiscordLinkToken token(UUID userId, String code) {
        return new DiscordLinkToken(
                UUID.randomUUID(), userId, sha256Hex(code), NOW.plusSeconds(600), null, NOW);
    }

    private String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
