package com.amane.infrastructure.adapter.in.web.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.User;
import com.amane.domain.model.UserDataExport;
import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.auth.CompleteOnboardingUseCase;
import com.amane.domain.port.in.auth.ExportUserDataUseCase;
import com.amane.domain.port.in.auth.ManageAccountDeletionUseCase;
import com.amane.domain.port.in.auth.UpdatePrivacySettingsUseCase;
import com.amane.domain.port.out.ClockPort;
import com.amane.infrastructure.adapter.in.web.exception.GlobalExceptionHandler;
import com.amane.infrastructure.adapter.in.web.security.ProblemDetailSecurityHandler;
import com.amane.infrastructure.config.SecurityConfig;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies OIDC security, AccountStatusFilter matrix (ADR-007), and all F-AUTH-001..006 / F-TRK-006 endpoints.
 */
@WebMvcTest(controllers = AuthProfileController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class AuthProfileControllerSecurityTest {

    private static final Instant NOW = Instant.parse("2026-12-26T21:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private CompleteOnboardingUseCase completeOnboardingUseCase;

    @MockitoBean
    private UpdatePrivacySettingsUseCase updatePrivacySettingsUseCase;

    @MockitoBean
    private ManageAccountDeletionUseCase manageAccountDeletionUseCase;

    @MockitoBean
    private ExportUserDataUseCase exportUserDataUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
    }

    @Test
    void rejectsUnauthenticatedRequestWithRfc9457401() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsUnverifiedEmailJwtWith401() throws Exception {
        mockMvc.perform(get("/api/v1/me")
                        .with(jwt().jwt(j -> j
                                .subject("sub-unverified")
                                .claim("email", "unverified@example.com")
                                .claim("email_verified", false))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("EMAIL_NOT_VERIFIED"));
    }

    @Test
    void pendingOnboardingUserCanReadMeAndCompleteOnboardingButIsBlockedFromOtherEndpoints() throws Exception {
        UUID userId = UUID.randomUUID();
        User pending = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-new"), eq("sakura@example.com")))
                .thenReturn(pending);
        when(authenticateUserUseCase.getUserById(userId)).thenReturn(pending);

        // Allowed: GET /api/v1/me
        mockMvc.perform(get("/api/v1/me").with(verifiedJwt("sub-new", "sakura@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("PENDING_ONBOARDING"))
                .andExpect(jsonPath("$.listVisibility").value("PUBLIC"))
                .andExpect(jsonPath("$.notesVisibility").value("PRIVATE"));

        // Blocked: GET /api/v1/me/export -> 403 ONBOARDING_REQUIRED
        mockMvc.perform(get("/api/v1/me/export").with(verifiedJwt("sub-new", "sakura@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("ONBOARDING_REQUIRED"));

        // Allowed: POST /api/v1/me/onboarding
        User activated = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        activated.completeOnboarding("Sakura01");
        when(completeOnboardingUseCase.completeOnboarding(eq(userId), any())).thenReturn(activated);

        mockMvc.perform(post("/api/v1/me/onboarding")
                        .with(verifiedJwt("sub-new", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Sakura01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.username").value("Sakura01"));
    }

    @Test
    void onboardingValidationAndUsernameConflictReturn400And409() throws Exception {
        UUID userId = UUID.randomUUID();
        User pending = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-new"), eq("sakura@example.com")))
                .thenReturn(pending);

        // Invalid username format -> 400
        mockMvc.perform(post("/api/v1/me/onboarding")
                        .with(verifiedJwt("sub-new", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bad_name!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // Duplicate username -> 409
        when(completeOnboardingUseCase.completeOnboarding(eq(userId), any()))
                .thenThrow(new ConflictException("USERNAME_ALREADY_TAKEN", "Already taken"));

        mockMvc.perform(post("/api/v1/me/onboarding")
                        .with(verifiedJwt("sub-new", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Sakura01\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("USERNAME_ALREADY_TAKEN"));
    }

    @Test
    void activeUserCanUpdatePrivacyLogoutDeleteAndExportData() throws Exception {
        UUID userId = UUID.randomUUID();
        User active = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        active.completeOnboarding("Sakura01");
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(active);

        // PATCH /api/v1/me (F-TRK-006)
        User updated = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        updated.completeOnboarding("Sakura01");
        updated.updateProfile(true, "Sci-fi fan", Visibility.FRIENDS_ONLY, Visibility.PUBLIC);
        when(updatePrivacySettingsUseCase.updateProfileAndPrivacy(eq(userId), any())).thenReturn(updated);

        mockMvc.perform(patch("/api/v1/me")
                        .with(verifiedJwt("sub-act", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bio\":\"Sci-fi fan\",\"listVisibility\":\"FRIENDS_ONLY\",\"notesVisibility\":\"PUBLIC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("Sci-fi fan"))
                .andExpect(jsonPath("$.listVisibility").value("FRIENDS_ONLY"))
                .andExpect(jsonPath("$.notesVisibility").value("PUBLIC"));

        // POST /api/v1/auth/logout (F-AUTH-003)
        mockMvc.perform(post("/api/v1/auth/logout").with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isNoContent());

        // GET /api/v1/me/export (F-AUTH-006)
        ExportedAnimeEntry entry = new ExportedAnimeEntry(
                UUID.randomUUID(),
                "Steins;Gate",
                new ExternalIds("9253", "9253"),
                WatchStatus.COMPLETED,
                24,
                2,
                10,
                "El Psy Kongroo",
                NOW
        );
        when(exportUserDataUseCase.exportUserData(userId)).thenReturn(
                new UserDataExport(
                        NOW,
                        active,
                        NotificationPreferences.defaultOptOut(userId, NOW),
                        List.of(entry),
                        List.of(new UserDataExport.ExportedFavoriteAnimeItem(
                                1, entry.animeId(), "Steins;Gate", entry.externalIds()
                        )),
                        List.of(new UserDataExport.ExportedEpisodeRating(entry.animeId(), "Steins;Gate", 2, 9, NOW))
                )
        );

        mockMvc.perform(get("/api/v1/me/export").with(verifiedJwt("sub-act", "sakura@example.com")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"amane-export.json\""))
                .andExpect(jsonPath("$.profile.username").value("Sakura01"))
                .andExpect(jsonPath("$.list[0].canonicalTitle").value("Steins;Gate"))
                .andExpect(jsonPath("$.list[0].externalIds.anilistId").value("9253"))
                .andExpect(jsonPath("$.favorites[0].displayOrder").value(1))
                .andExpect(jsonPath("$.favorites[0].canonicalTitle").value("Steins;Gate"))
                .andExpect(jsonPath("$.episodeRatings[0].score").value(9));

        // POST /api/v1/me/deletion-request (F-AUTH-004)
        User pendingDel = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        pendingDel.completeOnboarding("Sakura01");
        pendingDel.requestDeletion("Sakura01", NOW);
        when(manageAccountDeletionUseCase.requestDeletion(userId, "Sakura01")).thenReturn(pendingDel);

        mockMvc.perform(post("/api/v1/me/deletion-request")
                        .with(verifiedJwt("sub-act", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmUsername\":\"Sakura01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("PENDING_DELETION"))
                .andExpect(jsonPath("$.scheduledDeletionAt").exists());

        // Mismatch returns 422
        when(manageAccountDeletionUseCase.requestDeletion(userId, "WrongName"))
                .thenThrow(new DomainRuleViolationException("USERNAME_CONFIRMATION_MISMATCH", "Mismatch"));

        mockMvc.perform(post("/api/v1/me/deletion-request")
                        .with(verifiedJwt("sub-act", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmUsername\":\"WrongName\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("USERNAME_CONFIRMATION_MISMATCH"));
    }

    @Test
    void pendingDeletionUserIsBlockedExceptMeReactivateAndLogout() throws Exception {
        UUID userId = UUID.randomUUID();
        User pendingDel = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        pendingDel.completeOnboarding("Sakura01");
        pendingDel.requestDeletion("Sakura01", NOW);
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-del"), eq("sakura@example.com")))
                .thenReturn(pendingDel);

        // Blocked: PATCH /api/v1/me -> 403 ACCOUNT_PENDING_DELETION
        mockMvc.perform(patch("/api/v1/me")
                        .with(verifiedJwt("sub-del", "sakura@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bio\":\"nope\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING_DELETION"));

        // Allowed: POST /api/v1/me/reactivate (F-AUTH-005)
        User reactivated = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        reactivated.completeOnboarding("Sakura01");
        when(manageAccountDeletionUseCase.reactivateAccount(userId)).thenReturn(reactivated);

        mockMvc.perform(post("/api/v1/me/reactivate").with(verifiedJwt("sub-del", "sakura@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value(AccountStatus.ACTIVE.name()));
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
            verifiedJwt(String sub, String email) {
        return jwt().jwt(j -> j
                .subject(sub)
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", email)
                .claim("email_verified", true));
    }
}
