package com.amane.infrastructure.adapter.in.web.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.User;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.DiscordLinkStatus;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.IssuedDiscordLinkToken;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.RedeemedDiscordLink;
import com.amane.domain.port.out.ClockPort;
import com.amane.infrastructure.adapter.in.web.exception.GlobalExceptionHandler;
import com.amane.infrastructure.adapter.in.web.security.AccountStatusFilter;
import com.amane.infrastructure.adapter.in.web.security.ProblemDetailSecurityHandler;
import com.amane.infrastructure.config.SecurityConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies Discord link endpoints and M2M bot delegation (ADR-010, F-BOT-001..004, RN-014, RN-031).
 */
@WebMvcTest(controllers = DiscordIntegrationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class DiscordIntegrationControllerSecurityTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final String SNOWFLAKE = "123456789012345678";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DiscordIntegrationController controller;

    @MockitoBean
    private ManageDiscordLinkUseCase manageDiscordLinkUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
    }

    @Test
    void ordinaryUserCanReadGenerateAndUnlinkDiscord() throws Exception {
        UUID userId = UUID.randomUUID();
        User active = activeUser(userId);
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(active);
        when(manageDiscordLinkUseCase.getDiscordLinkStatus(userId))
                .thenReturn(new DiscordLinkStatus(true, SNOWFLAKE, NOW.minusSeconds(30)));
        when(manageDiscordLinkUseCase.generateLinkToken(userId))
                .thenReturn(new IssuedDiscordLinkToken("AMN-ABCDEFGH", NOW.plusSeconds(600), 600));

        mockMvc.perform(get("/api/v1/me/discord-link").with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true))
                .andExpect(jsonPath("$.discordUserId").value(SNOWFLAKE));

        mockMvc.perform(post("/api/v1/me/discord-link/token").with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("AMN-ABCDEFGH"))
                .andExpect(jsonPath("$.ttlSeconds").value(600));

        mockMvc.perform(delete("/api/v1/me/discord-link").with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isNoContent());
        verify(manageDiscordLinkUseCase).unlinkDiscordAccount(userId);
    }

    @Test
    void ordinaryUserSupplyingBotHeaderIsRejectedWith403ForbiddenBotHeader() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(activeUser(userId));

        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(verifiedJwt("sub-act", "sakura@example.com"))
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BOT_HEADER"));

        verify(manageDiscordLinkUseCase, never()).getDiscordLinkStatus(any());
    }

    @Test
    void ordinaryUserCallingBotEndpointsIsRejectedWith403BotRoleRequired() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(activeUser(userId));

        mockMvc.perform(post("/api/v1/bot/discord/link")
                        .with(verifiedJwt("sub-act", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AMN-ABCDEFGH\",\"discordUserId\":\"" + SNOWFLAKE + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("BOT_ROLE_REQUIRED"));

        mockMvc.perform(get("/api/v1/bot/discord/users/" + SNOWFLAKE)
                        .with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("BOT_ROLE_REQUIRED"));
    }

    @Test
    void botCanRedeemLinkCodeWithoutDelegationHeader() throws Exception {
        UUID userId = UUID.randomUUID();
        when(manageDiscordLinkUseCase.redeemLinkToken("AMN-ABCDEFGH", SNOWFLAKE))
                .thenReturn(new RedeemedDiscordLink(userId, "Sakura01", SNOWFLAKE, NOW));

        mockMvc.perform(post("/api/v1/bot/discord/link")
                        .with(botJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AMN-ABCDEFGH\",\"discordUserId\":\"" + SNOWFLAKE + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.username").value("Sakura01"))
                .andExpect(jsonPath("$.discordUserId").value(SNOWFLAKE));

        // Invalid payload is rejected by bean validation before the use case
        mockMvc.perform(post("/api/v1/bot/discord/link")
                        .with(botJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BAD\",\"discordUserId\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void botRedeemErrorMappingsReturn409And422() throws Exception {
        doThrow(new ConflictException("DISCORD_IDENTITY_ALREADY_LINKED", "Linked elsewhere"))
                .when(manageDiscordLinkUseCase).redeemLinkToken("AMN-ABCDEFGH", SNOWFLAKE);

        mockMvc.perform(post("/api/v1/bot/discord/link")
                        .with(botJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AMN-ABCDEFGH\",\"discordUserId\":\"" + SNOWFLAKE + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DISCORD_IDENTITY_ALREADY_LINKED"));

        doThrow(new DomainRuleViolationException("INVALID_OR_EXPIRED_LINK_CODE", "Expired"))
                .when(manageDiscordLinkUseCase).redeemLinkToken("AMN-ABCDEFGH", SNOWFLAKE);

        mockMvc.perform(post("/api/v1/bot/discord/link")
                        .with(botJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AMN-ABCDEFGH\",\"discordUserId\":\"" + SNOWFLAKE + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_LINK_CODE"));
    }

    @Test
    void botDelegatesActiveUserForProtectedEndpoints() throws Exception {
        UUID userId = UUID.randomUUID();
        User active = activeUser(userId);
        when(authenticateUserUseCase.findUserByIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(active));
        when(manageDiscordLinkUseCase.getDiscordLinkStatus(userId))
                .thenReturn(new DiscordLinkStatus(true, SNOWFLAKE, NOW));
        when(manageDiscordLinkUseCase.resolveLinkedUsername(userId, SNOWFLAKE))
                .thenReturn("Sakura01");

        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true))
                .andExpect(jsonPath("$.discordUserId").value(SNOWFLAKE));

        mockMvc.perform(get("/api/v1/bot/discord/users/" + SNOWFLAKE)
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Sakura01"));

        mockMvc.perform(get("/api/v1/bot/discord/users/not-a-snowflake")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        verify(authenticateUserUseCase, never()).authenticateOrProvision(any(), any(), any());
    }

    @Test
    void botDelegationValidatesHeaderAndLinkedActiveUserId() throws Exception {
        mockMvc.perform(get("/api/v1/me/discord-link").with(botJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_DISCORD_USER_ID"));

        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, "12345"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_DISCORD_USER_ID"));

        when(authenticateUserUseCase.findUserByIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.empty());
        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("DISCORD_ACCOUNT_NOT_LINKED"));
    }

    @Test
    void botDelegationPreservesAccountLifecycleMatrix() throws Exception {
        UUID userId = UUID.randomUUID();
        User deleted = activeUser(userId);
        deleted.requestDeletion("Sakura01", NOW);
        deleted.anonymizeForGdpr();
        when(authenticateUserUseCase.findUserByIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(deleted));
        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_DELETED"));

        User pendingOnboarding = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        when(authenticateUserUseCase.findUserByIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(pendingOnboarding));
        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ONBOARDING_REQUIRED"));

        User pendingDeletion = activeUser(userId);
        pendingDeletion.requestDeletion("Sakura01", NOW);
        when(authenticateUserUseCase.findUserByIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(pendingDeletion));
        mockMvc.perform(get("/api/v1/me/discord-link")
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING_DELETION"));
    }

    @Test
    void useCaseErrorsMappedToProblemDetails() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(activeUser(userId));
        doThrow(new DomainRuleViolationException("CANNOT_UNLINK_LAST_IDENTITY", "Last identity"))
                .when(manageDiscordLinkUseCase).unlinkDiscordAccount(userId);
        mockMvc.perform(delete("/api/v1/me/discord-link").with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("CANNOT_UNLINK_LAST_IDENTITY"));

        when(authenticateUserUseCase.findUserByIdentity("discord", SNOWFLAKE))
                .thenReturn(Optional.of(activeUser(userId)));
        when(manageDiscordLinkUseCase.resolveLinkedUsername(userId, SNOWFLAKE))
                .thenThrow(new ResourceNotFoundException("USER_NOT_FOUND", "User not found."));
        mockMvc.perform(get("/api/v1/bot/discord/users/" + SNOWFLAKE)
                        .with(botJwt())
                        .header(AccountStatusFilter.DISCORD_USER_ID_HEADER, SNOWFLAKE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("USER_NOT_FOUND"));
    }

    @Test
    void controllerRejectsBotEndpointsWhenBotAttributeMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThatThrownBy(() -> controller.redeemDiscordLinkToken(
                request,
                new DiscordIntegrationDtos.RedeemDiscordLinkRequest("AMN-ABCDEFGH", SNOWFLAKE)))
                .isInstanceOf(AccessDeniedDomainException.class)
                .hasFieldOrPropertyWithValue("errorCode", "BOT_ROLE_REQUIRED");
    }

    private User activeUser(UUID userId) {
        User user = User.createPendingOnboarding(userId, "sakura@example.com", NOW.minusSeconds(86400));
        user.completeOnboarding("Sakura01");
        return user;
    }

    private JwtRequestPostProcessor verifiedJwt(String sub, String email) {
        return jwt().jwt(j -> j
                .subject(sub)
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", email)
                .claim("email_verified", true));
    }

    private JwtRequestPostProcessor botJwt() {
        return jwt().jwt(j -> j
                .subject("service-account-amane-discord-bot")
                .issuer("http://localhost:8180/realms/amane")
                .claim("realm_access", Map.of("roles", List.of("ROLE_DISCORD_BOT")))
                .claim("scope", "bot:act-as"));
    }
}
