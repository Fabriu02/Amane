package com.amane.infrastructure.adapter.in.web.tracker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.User;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.tracker.ManageFavoriteAnimesUseCase;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = FavoriteAnimeController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class FavoriteAnimeControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ManageFavoriteAnimesUseCase manageFavoriteAnimesUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID userId;
    private Anime frieren;
    private Anime steinsGate;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
        userId = UUID.randomUUID();
        User active = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        active.completeOnboarding("Sakura01");
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(active);

        frieren = new Anime(
                UUID.randomUUID(), "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, 2023, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Fantasy"), List.of("Madhouse"), null, null
        );
        steinsGate = new Anime(
                UUID.randomUUID(), "Steins;Gate", AnimeFormat.TV, 24, 24, AiringStatus.FINISHED,
                null, 2011, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Sci-Fi"), List.of("White Fox"), null, null
        );
    }

    @Test
    void getMyFavoritesReturnsOrderedAnimeSummaries() throws Exception {
        when(manageFavoriteAnimesUseCase.getMyFavorites(userId)).thenReturn(List.of(steinsGate, frieren));

        mockMvc.perform(get("/api/v1/me/favorites").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(steinsGate.id().toString()))
                .andExpect(jsonPath("$.items[0].canonicalTitle").value("Steins;Gate"))
                .andExpect(jsonPath("$.items[1].id").value(frieren.id().toString()));
    }

    @Test
    void putMyFavoritesUpdatesAndReturnsHydratedItems() throws Exception {
        List<UUID> ids = List.of(frieren.id(), steinsGate.id());
        when(manageFavoriteAnimesUseCase.updateMyFavorites(eq(userId), eq(ids)))
                .thenReturn(List.of(frieren, steinsGate));

        mockMvc.perform(put("/api/v1/me/favorites")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeIds\":[\"" + frieren.id() + "\",\"" + steinsGate.id() + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].canonicalTitle").value("Frieren"))
                .andExpect(jsonPath("$.items[1].canonicalTitle").value("Steins;Gate"));
    }

    @Test
    void putMyFavoritesEmptyListClearsShowcase() throws Exception {
        when(manageFavoriteAnimesUseCase.updateMyFavorites(eq(userId), eq(List.of())))
                .thenReturn(List.of());

        mockMvc.perform(put("/api/v1/me/favorites")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeIds\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void putMyFavoritesMapsLimitExceededTo422() throws Exception {
        when(manageFavoriteAnimesUseCase.updateMyFavorites(eq(userId), any()))
                .thenThrow(new DomainRuleViolationException(
                        "FAVORITES_LIMIT_EXCEEDED",
                        "You can select at most 5 favorite animes (RN-046)."
                ));

        mockMvc.perform(put("/api/v1/me/favorites")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeIds\":[\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("FAVORITES_LIMIT_EXCEEDED"));
    }

    @Test
    void putMyFavoritesMapsDuplicateTo422() throws Exception {
        String duplicateId = UUID.randomUUID().toString();
        when(manageFavoriteAnimesUseCase.updateMyFavorites(eq(userId), any()))
                .thenThrow(new DomainRuleViolationException(
                        "DUPLICATE_FAVORITE_ANIME",
                        "Favorites list cannot contain duplicate animes (RN-046)."
                ));

        mockMvc.perform(put("/api/v1/me/favorites")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeIds\":[\"" + duplicateId + "\",\"" + duplicateId + "\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_FAVORITE_ANIME"));
    }

    @Test
    void putMyFavoritesMapsMissingAnimeTo404() throws Exception {
        UUID missingId = UUID.randomUUID();
        when(manageFavoriteAnimesUseCase.updateMyFavorites(eq(userId), any()))
                .thenThrow(new ResourceNotFoundException("ANIME_NOT_FOUND", "Anime not found: " + missingId));

        mockMvc.perform(put("/api/v1/me/favorites")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeIds\":[\"" + missingId + "\"]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ANIME_NOT_FOUND"));
    }

    @Test
    void putMyFavoritesRequiresAnimeIdsField() throws Exception {
        mockMvc.perform(put("/api/v1/me/favorites")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void favoritesEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/me/favorites"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/me/favorites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeIds\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
            verifiedJwt() {
        return jwt().jwt(j -> j
                .subject("sub-act")
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", "sakura@example.com")
                .claim("email_verified", true));
    }
}
