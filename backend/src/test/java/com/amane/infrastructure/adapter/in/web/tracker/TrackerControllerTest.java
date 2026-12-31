package com.amane.infrastructure.adapter.in.web.tracker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ProfileSocialRelationship;
import com.amane.domain.model.ProgressMode;
import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import com.amane.domain.port.in.tracker.DeleteAnimeEntryUseCase;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.FormatStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.GenreStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ProfileRecentActivityView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ProfileSocialContextView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.PublicUserProfileView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ReleaseDecadeStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ScoreBucketView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.StudioStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.UserTrackerStatsView;
import com.amane.domain.port.in.tracker.GetUserAnimeListUseCase;
import com.amane.domain.port.in.tracker.GetUserAnimeListUseCase.AnimeEntryPageResult;
import com.amane.domain.port.in.tracker.ManageRewatchUseCase;
import com.amane.domain.port.in.tracker.UpdateEpisodeProgressUseCase;
import com.amane.domain.port.out.ClockPort;
import com.amane.infrastructure.adapter.in.web.exception.GlobalExceptionHandler;
import com.amane.infrastructure.adapter.in.web.security.ProblemDetailSecurityHandler;
import com.amane.infrastructure.config.SecurityConfig;
import java.math.BigDecimal;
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

@WebMvcTest(controllers = TrackerController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailSecurityHandler.class})
class TrackerControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AddAnimeToListUseCase addAnimeToListUseCase;

    @MockitoBean
    private UpdateEpisodeProgressUseCase updateEpisodeProgressUseCase;

    @MockitoBean
    private ManageRewatchUseCase manageRewatchUseCase;

    @MockitoBean
    private DeleteAnimeEntryUseCase deleteAnimeEntryUseCase;

    @MockitoBean
    private GetUserAnimeListUseCase getUserAnimeListUseCase;

    @MockitoBean
    private GetPublicUserProfileUseCase getPublicUserProfileUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private ClockPort clockPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID userId;
    private UUID animeId;
    private Anime anime;
    private TrackedAnimeEntry trackedWithNotes;
    private TrackedAnimeEntry trackedMaskedNotes;

    @BeforeEach
    void setUp() {
        when(clockPort.nowUtc()).thenReturn(NOW);
        userId = UUID.randomUUID();
        animeId = UUID.randomUUID();

        User active = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        active.completeOnboarding("Sakura01");
        when(authenticateUserUseCase.authenticateOrProvision(any(), eq("sub-act"), eq("sakura@example.com")))
                .thenReturn(active);

        anime = new Anime(
                animeId, "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of(), List.of(), null, null
        );
        AnimeEntry entry = AnimeEntry.create(
                UUID.randomUUID(), userId, anime, WatchStatus.WATCHING, 9, "Private note", NOW
        );
        trackedWithNotes = new TrackedAnimeEntry(entry, anime, true);
        trackedMaskedNotes = new TrackedAnimeEntry(entry, anime, false);
    }

    @Test
    void supportsFullPersonalTrackerLifecycleAndMaskedNotesForOtherUsers() throws Exception {
        when(addAnimeToListUseCase.addAnime(eq(userId), any())).thenReturn(trackedWithNotes);
        when(updateEpisodeProgressUseCase.updateEntry(eq(userId), eq(animeId), any())).thenReturn(trackedWithNotes);
        when(updateEpisodeProgressUseCase.updateProgress(userId, animeId, ProgressMode.INCREMENT, null))
                .thenReturn(trackedWithNotes);
        when(manageRewatchUseCase.startRewatch(userId, animeId)).thenReturn(trackedWithNotes);
        when(manageRewatchUseCase.cancelRewatch(userId, animeId)).thenReturn(trackedWithNotes);
        when(getUserAnimeListUseCase.getMyList(userId, null, null, null, 0, 20))
                .thenReturn(new AnimeEntryPageResult(List.of(trackedWithNotes), 0, 20, 1, 1));
        when(getUserAnimeListUseCase.getUserList(userId, "Ren01", null, null, null, 0, 20))
                .thenReturn(new AnimeEntryPageResult(List.of(trackedMaskedNotes), 0, 20, 1, 1));
        UserTrackerStatsView stats = new UserTrackerStatsView(
                3, 1, 1, 1, 0, 0, 2, 22, 480, 1,
                new BigDecimal("8.50"), new BigDecimal("50.00"),
                List.of(), List.of(), List.of(), List.of(), List.of()
        );
        when(getPublicUserProfileUseCase.getPublicProfile(userId, "Ren01"))
                .thenReturn(new PublicUserProfileView(
                        "Ren01",
                        "Sci-fi fan",
                        Visibility.PUBLIC,
                        NOW,
                        true,
                        stats,
                        List.of(anime),
                        List.of(),
                        new ProfileSocialContextView(ProfileSocialRelationship.NONE, null, null, 0)
                ));

        mockMvc.perform(post("/api/v1/me/list")
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animeId\":\"" + animeId + "\",\"status\":\"WATCHING\",\"score\":9,\"notes\":\"Private note\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notes").value("Private note"));

        mockMvc.perform(patch("/api/v1/me/list/{animeId}", animeId)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":9}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/me/list/{animeId}/progress", animeId)
                        .with(verifiedJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"INCREMENT\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/me/list/{animeId}/rewatch", animeId).with(verifiedJwt()))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/me/list/{animeId}/rewatch", animeId).with(verifiedJwt()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/list").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].notes").value("Private note"));

        // Public user profile endpoint
        mockMvc.perform(get("/api/v1/users/Ren01").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Ren01"))
                .andExpect(jsonPath("$.canViewContent").value(true))
                .andExpect(jsonPath("$.stats.totalEntries").value(3))
                .andExpect(jsonPath("$.stats.totalMinutesWatched").value(480))
                .andExpect(jsonPath("$.stats.completionRatePercent").value(50.0))
                .andExpect(jsonPath("$.stats.meanScore").value(8.5))
                .andExpect(jsonPath("$.favorites[0].id").value(animeId.toString()))
                .andExpect(jsonPath("$.recentActivity").isArray())
                .andExpect(jsonPath("$.socialContext.relationship").value("NONE"));

        // RN-025: notes masked to null when viewer lacks permission
        mockMvc.perform(get("/api/v1/users/Ren01/list").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].notes").isEmpty());

        mockMvc.perform(delete("/api/v1/me/list/{animeId}", animeId).with(verifiedJwt()))
                .andExpect(status().isNoContent());
    }

    @Test
    void listEndpointsAcceptGenreAndQueryFilters() throws Exception {
        when(getUserAnimeListUseCase.getMyList(userId, null, "Fantasy", "Frieren", 0, 20))
                .thenReturn(new AnimeEntryPageResult(List.of(trackedWithNotes), 0, 20, 1, 1));
        when(getUserAnimeListUseCase.getUserList(userId, "Ren01", null, "Sci-Fi", null, 0, 20))
                .thenReturn(new AnimeEntryPageResult(List.of(trackedMaskedNotes), 0, 20, 1, 1));

        mockMvc.perform(get("/api/v1/me/list")
                        .param("genre", "Fantasy")
                        .param("q", "Frieren")
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].notes").value("Private note"));

        mockMvc.perform(get("/api/v1/users/Ren01/list")
                        .param("genre", "Sci-Fi")
                        .with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].notes").isEmpty());
    }

    @Test
    void publicProfileResponseSerializesFullAnalyticsActivityAndPrivateZeroLeak() throws Exception {
        UserTrackerStatsView stats = new UserTrackerStatsView(
                3, 1, 1, 1, 0, 0, 2, 22, 480, 1,
                new BigDecimal("8.50"), new BigDecimal("50.00"),
                List.of(new ScoreBucketView(9, 1)),
                List.of(new GenreStatView("Fantasy", 2, 480, new BigDecimal("8.50"))),
                List.of(new StudioStatView("Madhouse", 2, new BigDecimal("8.50"))),
                List.of(new FormatStatView(AnimeFormat.TV, 2, 480)),
                List.of(new ReleaseDecadeStatView("2020s", 2, new BigDecimal("8.50")))
        );
        ProfileRecentActivityView activity = new ProfileRecentActivityView(
                anime, WatchStatus.WATCHING, 5, 1, 9, NOW
        );
        UUID friendshipId = UUID.randomUUID();
        when(getPublicUserProfileUseCase.getPublicProfile(userId, "Ren01"))
                .thenReturn(new PublicUserProfileView(
                        "Ren01", "Bio", Visibility.PUBLIC, NOW, true, stats,
                        List.of(anime), List.of(activity),
                        new ProfileSocialContextView(ProfileSocialRelationship.FRIENDS, friendshipId, 94, 2)
                ));

        mockMvc.perform(get("/api/v1/users/Ren01").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.scoreDistribution[0].score").value(9))
                .andExpect(jsonPath("$.stats.topGenres[0].genre").value("Fantasy"))
                .andExpect(jsonPath("$.stats.topStudios[0].studio").value("Madhouse"))
                .andExpect(jsonPath("$.stats.formatBreakdown[0].format").value("TV"))
                .andExpect(jsonPath("$.stats.releaseYearBreakdown[0].decade").value("2020s"))
                .andExpect(jsonPath("$.recentActivity[0].anime.id").value(animeId.toString()))
                .andExpect(jsonPath("$.recentActivity[0].episodesWatched").value(5))
                .andExpect(jsonPath("$.recentActivity[0].score").value(9))
                .andExpect(jsonPath("$.recentActivity[0].notes").doesNotExist())
                .andExpect(jsonPath("$.socialContext.relationship").value("FRIENDS"))
                .andExpect(jsonPath("$.socialContext.friendshipId").value(friendshipId.toString()))
                .andExpect(jsonPath("$.socialContext.compatibilityPercent").value(94))
                .andExpect(jsonPath("$.socialContext.sharedAnimesCount").value(2));

        when(getPublicUserProfileUseCase.getPublicProfile(userId, "Ren01"))
                .thenReturn(new PublicUserProfileView(
                        "Ren01", "Bio", Visibility.PRIVATE, NOW, false,
                        UserTrackerStatsView.empty(), List.of(), List.of(),
                        new ProfileSocialContextView(ProfileSocialRelationship.NONE, null, null, 0)
                ));

        mockMvc.perform(get("/api/v1/users/Ren01").with(verifiedJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canViewContent").value(false))
                .andExpect(jsonPath("$.stats.totalEntries").value(0))
                .andExpect(jsonPath("$.stats.meanScore").isEmpty())
                .andExpect(jsonPath("$.stats.topGenres").isEmpty())
                .andExpect(jsonPath("$.favorites").isEmpty())
                .andExpect(jsonPath("$.recentActivity").isEmpty())
                .andExpect(jsonPath("$.socialContext.compatibilityPercent").isEmpty());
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
