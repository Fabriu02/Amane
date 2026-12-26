package com.amane.infrastructure.adapter.in.web.social;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.Notification;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.User;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.notification.ManageNotificationUseCase;
import com.amane.domain.port.in.notification.ManageNotificationUseCase.NotificationPageResult;
import com.amane.domain.port.in.social.ManageFriendshipUseCase;
import com.amane.domain.port.in.social.ManageFriendshipUseCase.FriendshipPageResult;
import com.amane.domain.port.in.social.ManageFriendshipUseCase.FriendshipView;
import com.amane.domain.port.in.social.ManageRecommendationUseCase;
import com.amane.domain.port.in.social.ManageRecommendationUseCase.RecommendationPageResult;
import com.amane.domain.port.in.social.ManageRecommendationUseCase.RecommendationView;
import com.amane.domain.port.in.social.ManageUserBlockUseCase;
import com.amane.domain.port.in.social.ManageUserBlockUseCase.BlockedUserView;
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
 * Verifies Social, Blocks, Recommendations, Notifications endpoints and Bucket4j 15 req/min 429 rate limit (RN-034).
 */
@WebMvcTest(controllers = {SocialController.class, NotificationController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class SocialAndNotificationControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ManageFriendshipUseCase friendshipUseCase;

    @MockitoBean
    private ManageUserBlockUseCase userBlockUseCase;

    @MockitoBean
    private ManageRecommendationUseCase recommendationUseCase;

    @MockitoBean
    private ManageNotificationUseCase notificationUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID userId;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
        userId = UUID.randomUUID();
        User active = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        active.completeOnboarding("Sakura01");
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-soc"), eq("sakura@example.com")))
                .thenReturn(active);
    }

    @Test
    void supportsSocialBlocksRecommendationsAndNotificationsEndpoints() throws Exception {
        UUID friendId = UUID.randomUUID();
        UUID friendshipId = UUID.randomUUID();
        UUID recId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();

        Anime frieren = new Anime(
                animeId, "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of(), List.of(), null, null
        );
        FriendshipView fv = new FriendshipView(friendshipId, friendId, "Bob01", FriendshipStatus.PENDING, NOW);
        RecommendationView rv = new RecommendationView(
                recId, "Sakura01", "Bob01", frieren, "Watch this masterpiece!", RecommendationStatus.PENDING, NOW
        );
        Notification notif = Notification.createUnread(
                notifId, userId, NotificationType.RECOMMENDATION_RECEIVED, "Rec", "Body", "/buzon", NOW
        );

        when(friendshipUseCase.listFriendships(eq(userId), any(), eq(0), eq(20)))
                .thenReturn(new FriendshipPageResult(List.of(fv), 0, 20, 1, 1));
        when(friendshipUseCase.acceptFriendRequest(userId, friendshipId)).thenReturn(fv);
        when(userBlockUseCase.listBlockedUsers(userId))
                .thenReturn(List.of(new BlockedUserView(friendId, "Bob01", NOW)));
        when(recommendationUseCase.getInbox(eq(userId), any(), any(), eq(0), eq(20)))
                .thenReturn(new RecommendationPageResult(List.of(rv), 0, 20, 1, 1));
        when(recommendationUseCase.acceptRecommendation(eq(userId), eq(recId), any())).thenReturn(rv);
        when(notificationUseCase.listNotifications(userId, false, 0, 20))
                .thenReturn(new NotificationPageResult(List.of(notif), 1, 0, 20, 1, 1));
        when(notificationUseCase.getPreferences(userId))
                .thenReturn(NotificationPreferences.defaultOptOut(userId, NOW));
        when(notificationUseCase.updatePreferences(userId, true, false, true))
                .thenReturn(new NotificationPreferences(userId, true, false, true, NOW));

        mockMvc.perform(get("/api/v1/friendships").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].friendUsername").value("Bob01"));

        mockMvc.perform(post("/api/v1/friendships/{id}/accept", friendshipId).with(verifiedJwt()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/friendships/{id}/reject", friendshipId).with(verifiedJwt()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/friendships/{id}", friendshipId).with(verifiedJwt()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/blocks").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("Bob01"));
        mockMvc.perform(post("/api/v1/blocks").with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUsername\":\"Bob01\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/blocks/{id}", friendId).with(verifiedJwt()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/recommendations").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reason").value("Watch this masterpiece!"));
        mockMvc.perform(post("/api/v1/recommendations/{id}/accept", recId).with(verifiedJwt()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/recommendations/{id}/dismiss", recId).with(verifiedJwt()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me/notifications").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
        mockMvc.perform(patch("/api/v1/me/notifications/{id}/read", notifId).with(verifiedJwt()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/notification-preferences").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailRecommendations").value(false));
        mockMvc.perform(put("/api/v1/me/notification-preferences").with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailRecommendations\":true,\"emailFriendRequests\":false,\"emailSequels\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailSequels").value(true));
    }

    @Test
    void bucket4jRateLimiterEnforces15ReqPerMinuteWith429AndRetryAfter() throws Exception {
        UUID friendId = UUID.randomUUID();
        FriendshipView fv = new FriendshipView(UUID.randomUUID(), friendId, "Bob01", FriendshipStatus.PENDING, NOW);
        when(friendshipUseCase.sendFriendRequest(userId, "Bob01")).thenReturn(fv);

        for (int i = 0; i < 15; i++) {
            mockMvc.perform(post("/api/v1/friendships")
                            .with(verifiedJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetUsername\":\"Bob01\"}"))
                    .andExpect(status().isCreated());
        }

        // 16th request within the same minute -> HTTP 429 + Retry-After (RN-034)
        mockMvc.perform(post("/api/v1/friendships")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUsername\":\"Bob01\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMIT_EXCEEDED"));
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
            verifiedJwt() {
        return jwt().jwt(j -> j
                .subject("sub-soc")
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", "sakura@example.com")
                .claim("email_verified", true));
    }
}
