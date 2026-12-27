package com.amane.infrastructure.adapter.in.web.discovery;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.RelationType;
import com.amane.domain.model.User;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase.SequelAlertPageResult;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase.SequelAlertView;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase.DiscoveryItem;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase.DiscoveryResult;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = DiscoveryAndNewsController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class DiscoveryAndNewsControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetAffinityRecommendationsUseCase discoveryUseCase;

    @MockitoBean
    private GetSequelFeedUseCase sequelFeedUseCase;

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
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-disc"), eq("sakura@example.com")))
                .thenReturn(active);
    }

    @Test
    void returnsDiscoveryAndSequelAlertsForActiveUser() throws Exception {
        Anime frieren = new Anime(
                UUID.randomUUID(), "Sousou no Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Fantasy"), List.of("Madhouse"), null, null
        );
        Anime sequel = new Anime(
                UUID.randomUUID(), "Sousou no Frieren 2nd Season", AnimeFormat.TV, null, 24, AiringStatus.NOT_YET_AIRED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Fantasy"), List.of("Madhouse"), null, null
        );

        when(discoveryUseCase.getDiscovery(eq(userId), eq(15), any())).thenReturn(new DiscoveryResult(
                false,
                List.of(new DiscoveryItem(frieren, "Suggested because of your affinity for studio Madhouse"))
        ));
        when(sequelFeedUseCase.getSequelAlerts(userId, 0, 20)).thenReturn(new SequelAlertPageResult(
                List.of(new SequelAlertView(frieren, sequel, RelationType.SEQUEL)), 0, 20, 1, 1
        ));

        mockMvc.perform(get("/api/v1/me/discovery")
                        .header("Accept-Language", "en-US")
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coldStart").value(false))
                .andExpect(jsonPath("$.items[0].explanation").value("Suggested because of your affinity for studio Madhouse"));

        mockMvc.perform(get("/api/v1/me/news/sequels").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].relationType").value("SEQUEL"))
                .andExpect(jsonPath("$.content[0].sequelAnime.canonicalTitle").value("Sousou no Frieren 2nd Season"));
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
            verifiedJwt() {
        return jwt().jwt(j -> j
                .subject("sub-disc")
                .issuer("http://localhost:8180/realms/amane")
                .claim("email", "sakura@example.com")
                .claim("email_verified", true));
    }
}
