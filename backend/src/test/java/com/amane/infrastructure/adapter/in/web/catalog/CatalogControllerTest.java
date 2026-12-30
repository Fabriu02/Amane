package com.amane.infrastructure.adapter.in.web.catalog;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.RewatchMetric;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.catalog.GetAnimeDetailsUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.CatalogFeedResult;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.SeasonalFeedResult;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase.AnimeSearchResult;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies public GUEST access to catalog endpoints, parameter validation, and DTO contracts (F-TRK-001, F-NOT-001).
 */
@WebMvcTest(controllers = CatalogController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class CatalogControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchAnimeUseCase searchAnimeUseCase;

    @MockitoBean
    private GetAnimeDetailsUseCase getAnimeDetailsUseCase;

    @MockitoBean
    private GetTrendingAndSeasonalUseCase getTrendingAndSeasonalUseCase;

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
    void guestCanSearchViewDetailsTrendingAndSeasonalWithoutToken() throws Exception {
        UUID animeId = UUID.randomUUID();
        Anime frieren = new Anime(
                animeId, "Sousou no Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                AnimeSeason.FALL, 2023, LocalDate.of(2023, 9, 29), "https://img/frieren.jpg",
                new BigDecimal("9.10"), CatalogStatus.LINKED, NOW,
                new ExternalIds("154587", "52991"), List.of(), List.of("Adventure"), List.of("Madhouse"),
                new RewatchMetric(new BigDecimal("18.50"), 20, "REPRESENTATIVE_SAMPLE"), List.of()
        );

        when(searchAnimeUseCase.search(any()))
                .thenReturn(new AnimeSearchResult(List.of(frieren), 0, 20, 1, 1, false));
        when(getAnimeDetailsUseCase.getById(animeId)).thenReturn(frieren);
        when(getTrendingAndSeasonalUseCase.getTrending())
                .thenReturn(new CatalogFeedResult(List.of(frieren), false));
        when(getTrendingAndSeasonalUseCase.getSeasonal(SeasonalSort.SCORE))
                .thenReturn(new SeasonalFeedResult(AnimeSeason.FALL, 2026, List.of(frieren), true));

        mockMvc.perform(get("/api/v1/animes").param("q", "Frieren").param("format", "TV"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catalogDegraded").value(false))
                .andExpect(jsonPath("$.content[0].canonicalTitle").value("Sousou no Frieren"))
                .andExpect(jsonPath("$.content[0].genres[0]").value("Adventure"));

        // Flexible 1-char searches are accepted (ADR-003 L2-only path), no longer 400 for <3
        mockMvc.perform(get("/api/v1/animes").param("q", "a"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/animes").param("q", "86"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/animes/{id}", animeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalIds.malId").value("52991"))
                .andExpect(jsonPath("$.rewatchMetric.confidenceLabel").value("REPRESENTATIVE_SAMPLE"));

        mockMvc.perform(get("/api/v1/catalog/trending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].format").value("TV"));

        mockMvc.perform(get("/api/v1/catalog/seasonal").param("sort", "SCORE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.season").value("FALL"))
                .andExpect(jsonPath("$.seasonYear").value(2026))
                .andExpect(jsonPath("$.catalogDegraded").value(true));

        when(getTrendingAndSeasonalUseCase.getCommunityTop(AnimeFormat.TV, 20)).thenReturn(List.of(frieren));
        mockMvc.perform(get("/api/v1/catalog/top").param("format", "TV"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].canonicalTitle").value("Sousou no Frieren"));
    }

    @Test
    void searchRejectsEmptyOrOverlongQueryWith400ValidationError() throws Exception {
        mockMvc.perform(get("/api/v1/animes").param("q", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/animes").param("q", "x".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void guestCanUseSuggestAndGenresWithoutToken() throws Exception {
        Anime frieren = new Anime(
                UUID.randomUUID(), "Sousou no Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                AnimeSeason.FALL, 2023, null, null, new BigDecimal("9.10"), CatalogStatus.LINKED, NOW,
                new ExternalIds("154587", "52991"), List.of(), List.of("Fantasy"), List.of(), null, null
        );
        when(searchAnimeUseCase.suggest("Fri", null, null, 8)).thenReturn(List.of(frieren));
        when(searchAnimeUseCase.listAvailableGenres()).thenReturn(List.of("Action", "Fantasy"));

        mockMvc.perform(get("/api/v1/catalog/suggest").param("q", "Fri"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].canonicalTitle").value("Sousou no Frieren"))
                .andExpect(jsonPath("$.items[0].genres[0]").value("Fantasy"));

        mockMvc.perform(get("/api/v1/catalog/genres"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0]").value("Action"))
                .andExpect(jsonPath("$.items[1]").value("Fantasy"));
    }

    @Test
    void suggestRejectsMissingOrBlankQueryWith400ValidationError() throws Exception {
        mockMvc.perform(get("/api/v1/catalog/suggest"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/catalog/suggest").param("q", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }
}
