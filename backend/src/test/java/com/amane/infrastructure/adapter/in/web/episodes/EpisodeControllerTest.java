package com.amane.infrastructure.adapter.in.web.episodes;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.User;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.AnimeEpisodeItem;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.AnimeEpisodesOverview;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.EpisodeHeatmapCell;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.EpisodePage;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.EpisodesSummary;
import com.amane.domain.port.in.tracker.ManageAnimeEpisodeRatingUseCase;
import com.amane.domain.port.in.tracker.ManageAnimeEpisodeRatingUseCase.AnimeEpisodeView;
import com.amane.domain.port.out.ClockPort;
import com.amane.infrastructure.adapter.in.web.exception.GlobalExceptionHandler;
import com.amane.infrastructure.adapter.in.web.security.ProblemDetailSecurityHandler;
import com.amane.infrastructure.config.SecurityConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

/**
 * MockMvc tests for EpisodeController covering public GUEST heatmap access, ACTIVE viewer scores,
 * episode rating PUT/DELETE contracts, validation, 401/404/422 error mapping
 * (F-TRK-008..009, RN-044..045, ADR-012).
 */
@WebMvcTest(controllers = EpisodeController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class EpisodeControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetAnimeEpisodesUseCase getAnimeEpisodesUseCase;

    @MockitoBean
    private ManageAnimeEpisodeRatingUseCase manageAnimeEpisodeRatingUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID userId;
    private UUID animeId;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
        userId = UUID.randomUUID();
        animeId = UUID.randomUUID();

        User active = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        active.completeOnboarding("Sakura01");
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(active);
    }

    @Test
    void guestCanReadEpisodeHeatmapWithoutTokenAndSeesJsonContract() throws Exception {
        when(getAnimeEpisodesUseCase.getAnimeEpisodes(animeId, null, 0, 25))
                .thenReturn(sampleOverview(null));

        mockMvc.perform(get("/api/v1/animes/{animeId}/episodes", animeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.animeId").value(animeId.toString()))
                .andExpect(jsonPath("$.summary.totalEpisodes").value(12))
                .andExpect(jsonPath("$.summary.knownEpisodesCount").value(2))
                .andExpect(jsonPath("$.summary.airedEpisodesCount").value(1))
                .andExpect(jsonPath("$.summary.ratedEpisodesCount").value(1))
                .andExpect(jsonPath("$.summary.highestRatedEpisodeNumber").value(1))
                .andExpect(jsonPath("$.summary.highestRatedEpisodeScore").value(8.57))
                .andExpect(jsonPath("$.summary.lowestRatedEpisodeNumber").value(1))
                .andExpect(jsonPath("$.summary.lowestRatedEpisodeScore").value(8.57))
                .andExpect(jsonPath("$.summary.catalogDegraded").value(false))
                .andExpect(jsonPath("$.heatmap[0].episodeNumber").value(1))
                .andExpect(jsonPath("$.heatmap[0].aired").value(true))
                .andExpect(jsonPath("$.heatmap[0].isFiller").value(true))
                .andExpect(jsonPath("$.heatmap[0].isRecap").value(false))
                .andExpect(jsonPath("$.heatmap[0].communityScore").value(8.57))
                .andExpect(jsonPath("$.heatmap[0].voteCount").value(1))
                .andExpect(jsonPath("$.heatmap[0].confidenceLabel").value("IN_CALIBRATION"))
                .andExpect(jsonPath("$.heatmap[0].externalScore").value(8.5))
                .andExpect(jsonPath("$.heatmap[0].userScore").doesNotExist())
                .andExpect(jsonPath("$.page.page").value(0))
                .andExpect(jsonPath("$.page.size").value(25))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.page.totalPages").value(1))
                .andExpect(jsonPath("$.page.content[0].episodeNumber").value(1))
                .andExpect(jsonPath("$.page.content[0].romanjiTitle").value("Romaji 1"))
                .andExpect(jsonPath("$.page.content[0].airedDate").value("2026-12-01"))
                .andExpect(jsonPath("$.page.content[0].isFiller").value(true))
                .andExpect(jsonPath("$.page.content[0].isRecap").value(false));
    }

    @Test
    void authenticatedActiveUserReceivesOwnUserScoresAndPaginationParams() throws Exception {
        when(getAnimeEpisodesUseCase.getAnimeEpisodes(animeId, userId, 1, 10))
                .thenReturn(sampleOverview(9));

        mockMvc.perform(get("/api/v1/animes/{animeId}/episodes", animeId)
                        .param("page", "1")
                        .param("size", "10")
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heatmap[0].userScore").value(9));
    }

    @Test
    void getEpisodesRejectsInvalidPaginationWith400() throws Exception {
        mockMvc.perform(get("/api/v1/animes/{animeId}/episodes", animeId).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/animes/{animeId}/episodes", animeId).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/animes/{animeId}/episodes", animeId).param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void getEpisodesMapsNotFoundFromUseCase() throws Exception {
        when(getAnimeEpisodesUseCase.getAnimeEpisodes(animeId, null, 0, 25))
                .thenThrow(new ResourceNotFoundException("ANIME_NOT_FOUND", "Anime not found"));

        mockMvc.perform(get("/api/v1/animes/{animeId}/episodes", animeId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ANIME_NOT_FOUND"));
    }

    @Test
    void activeUserCanRateAndDeleteEpisodeRating() throws Exception {
        when(manageAnimeEpisodeRatingUseCase.rateEpisode(userId, animeId, 2, 9))
                .thenReturn(sampleView(9));
        when(manageAnimeEpisodeRatingUseCase.deleteEpisodeRating(userId, animeId, 2))
                .thenReturn(sampleView(null));

        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 2)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.episodeNumber").value(2))
                .andExpect(jsonPath("$.aired").value(true))
                .andExpect(jsonPath("$.isFiller").value(false))
                .andExpect(jsonPath("$.isRecap").value(true))
                .andExpect(jsonPath("$.communityScore").value(8.33))
                .andExpect(jsonPath("$.voteCount").value(1))
                .andExpect(jsonPath("$.confidenceLabel").value("IN_CALIBRATION"))
                .andExpect(jsonPath("$.externalScore").value(7.5))
                .andExpect(jsonPath("$.userScore").value(9));

        mockMvc.perform(delete("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 2)
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.episodeNumber").value(2))
                .andExpect(jsonPath("$.userScore").doesNotExist());

        verify(manageAnimeEpisodeRatingUseCase).rateEpisode(userId, animeId, 2, 9);
        verify(manageAnimeEpisodeRatingUseCase).deleteEpisodeRating(userId, animeId, 2);
    }

    @Test
    void ratingRequiresAuthenticationAndValidatesPayload() throws Exception {
        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":9}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 1)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 1)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":11}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 1)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 0)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":8}"))
                .andExpect(status().isBadRequest());

        verify(manageAnimeEpisodeRatingUseCase, never()).rateEpisode(any(), any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void ratingMapsDomainRuleViolationsTo422AndMissingEpisodeTo404() throws Exception {
        when(manageAnimeEpisodeRatingUseCase.rateEpisode(userId, animeId, 3, 8))
                .thenThrow(new DomainRuleViolationException("EPISODE_NOT_YET_AIRED", "Episode has not aired yet."));
        when(manageAnimeEpisodeRatingUseCase.deleteEpisodeRating(userId, animeId, 99))
                .thenThrow(new ResourceNotFoundException("EPISODE_NOT_FOUND", "Episode not found"));

        mockMvc.perform(put("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 3)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":8}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("EPISODE_NOT_YET_AIRED"));

        mockMvc.perform(delete("/api/v1/animes/{animeId}/episodes/{episodeNumber}/rating", animeId, 99)
                        .with(verifiedJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("EPISODE_NOT_FOUND"));
    }

    private AnimeEpisodesOverview sampleOverview(Integer userScore) {
        EpisodesSummary summary = new EpisodesSummary(
                12, 2, 1, 1, 1, new BigDecimal("8.57"), 1, new BigDecimal("8.57"), false
        );
        List<EpisodeHeatmapCell> heatmap = List.of(
                new EpisodeHeatmapCell(
                        1, "Ep 1", true, true, false,
                        new BigDecimal("8.57"), 1L, "IN_CALIBRATION", new BigDecimal("8.50"), userScore
                ),
                new EpisodeHeatmapCell(
                        2, null, false, false, true,
                        null, 0L, null, null, null
                )
        );
        List<AnimeEpisodeItem> items = List.of(
                new AnimeEpisodeItem(
                        1, "Ep 1", "Romaji 1", LocalDate.of(2026, 12, 1), true, true, false,
                        new BigDecimal("8.57"), 1L, "IN_CALIBRATION", new BigDecimal("8.50"), userScore
                ),
                new AnimeEpisodeItem(
                        2, null, null, null, false, false, true,
                        null, 0L, null, null, null
                )
        );
        EpisodePage page = new EpisodePage(0, 25, 2, 1, items);
        return new AnimeEpisodesOverview(animeId, summary, heatmap, page);
    }

    private AnimeEpisodeView sampleView(Integer userScore) {
        return new AnimeEpisodeView(
                2, "Ep 2", "Romaji 2", LocalDate.of(2026, 12, 8), true, false, true,
                new BigDecimal("8.33"), 1L, "IN_CALIBRATION", new BigDecimal("7.50"), userScore
        );
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor verifiedJwt() {
        return jwt().jwt(j -> j
                .subject("sub-act")
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", "sakura@example.com")
                .claim("email_verified", true));
    }
}
