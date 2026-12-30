package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ProgressMode;
import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.AddAnimeCommand;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.PublicUserProfileView;
import com.amane.domain.port.in.tracker.GetUserAnimeListUseCase.AnimeEntryPageResult;
import com.amane.domain.port.in.tracker.UpdateEpisodeProgressUseCase.UpdateEntryCommand;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.AnimeEntryRepositoryPort.EntryPage;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionOperations;

class TrackerServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private AnimeEntryRepositoryPort entryRepositoryPort;
    private AnimeRepositoryPort animeRepositoryPort;
    private UserRepositoryPort userRepositoryPort;
    private SocialRelationLookupPort socialRelationLookupPort;
    private TrackerService service;

    @BeforeEach
    void setUp() {
        entryRepositoryPort = mock(AnimeEntryRepositoryPort.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        userRepositoryPort = mock(UserRepositoryPort.class);
        socialRelationLookupPort = mock(SocialRelationLookupPort.class);
        IdGeneratorPort idGeneratorPort = UUID::randomUUID;
        ClockPort clockPort = () -> NOW;
        service = new TrackerService(
                entryRepositoryPort,
                animeRepositoryPort,
                userRepositoryPort,
                socialRelationLookupPort,
                idGeneratorPort,
                clockPort,
                TransactionOperations.withoutTransaction()
        );
    }

    @Test
    void addAnimeRejectsDuplicateAndCreatesEntry() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = sampleAnime(animeId, 12);
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(entryRepositoryPort.existsByUserIdAndAnimeId(userId, animeId)).thenReturn(false);
        when(entryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        TrackedAnimeEntry created = service.addAnime(
                userId,
                new AddAnimeCommand(animeId, WatchStatus.PLANNING, null, "Excited")
        );
        assertThat(created.entry().getStatus()).isEqualTo(WatchStatus.PLANNING);

        when(entryRepositoryPort.existsByUserIdAndAnimeId(userId, animeId)).thenReturn(true);
        assertThatThrownBy(() -> service.addAnime(
                userId,
                new AddAnimeCommand(animeId, WatchStatus.PLANNING, null, null)
        ))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", "DUPLICATE_ANIME_ENTRY");
    }

    @Test
    void updateProgressRetriesOnOptimisticLockConflictAndThrows409WhenExhausted() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = sampleAnime(animeId, 12);
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(entryRepositoryPort.findByUserIdAndAnimeId(userId, animeId))
                .thenAnswer(inv -> Optional.of(AnimeEntry.create(
                        UUID.randomUUID(), userId, anime, WatchStatus.WATCHING, null, null, NOW
                )));

        // Succeeds on 2nd attempt after 1 optimistic lock failure
        when(entryRepositoryPort.save(any(AnimeEntry.class)))
                .thenThrow(new OptimisticLockingFailureException("stale version"))
                .thenAnswer(inv -> inv.getArgument(0));

        TrackedAnimeEntry updated = service.updateProgress(userId, animeId, ProgressMode.INCREMENT, null);
        assertThat(updated.entry().getEpisodesWatched()).isEqualTo(1);
        verify(entryRepositoryPort, times(2)).save(any(AnimeEntry.class));

        // Exhausted retries (3 attempts) -> 409 CONCURRENT_UPDATE
        when(entryRepositoryPort.save(any(AnimeEntry.class)))
                .thenThrow(new OptimisticLockingFailureException("always stale"));

        assertThatThrownBy(() -> service.updateProgress(userId, animeId, ProgressMode.INCREMENT, null))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", "CONCURRENT_UPDATE");
    }

    @Test
    void updateDetailsRewatchDeleteAndUserListPrivacyWorkCorrectly() {
        UUID userId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = sampleAnime(animeId, 12);
        AnimeEntry entry = AnimeEntry.create(UUID.randomUUID(), userId, anime, WatchStatus.WATCHING, null, "Secret", NOW);

        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(entryRepositoryPort.findByUserIdAndAnimeId(userId, animeId)).thenReturn(Optional.of(entry));
        when(entryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        TrackedAnimeEntry completed = service.updateEntry(
                userId, animeId, new UpdateEntryCommand(WatchStatus.COMPLETED, true, 9, false, null)
        );
        assertThat(completed.entry().getStatus()).isEqualTo(WatchStatus.COMPLETED);

        TrackedAnimeEntry rewatching = service.startRewatch(userId, animeId);
        assertThat(rewatching.entry().isRewatchActive()).isTrue();

        TrackedAnimeEntry cancelled = service.cancelRewatch(userId, animeId);
        assertThat(cancelled.entry().isRewatchActive()).isFalse();

        // User list respects notes privacy (PUBLIC list, PRIVATE notes -> includeNotes = false)
        User owner = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        owner.completeOnboarding("Sakura01");
        owner.updateProfile(false, null, Visibility.PUBLIC, Visibility.PRIVATE);
        when(userRepositoryPort.findByUsernameIgnoreCase("Sakura01")).thenReturn(Optional.of(owner));
        when(socialRelationLookupPort.isBlockedInEitherDirection(viewerId, userId)).thenReturn(false);
        when(socialRelationLookupPort.areAcceptedFriends(viewerId, userId)).thenReturn(false);
        when(entryRepositoryPort.findByUserId(userId, null, null, null, 0, 20))
                .thenReturn(new EntryPage(List.of(entry), 1, 1));

        AnimeEntryPageResult otherList = service.getUserList(viewerId, "Sakura01", null, 0, 20);
        assertThat(otherList.content()).hasSize(1);
        assertThat(otherList.content().getFirst().includeNotes()).isFalse();

        AnimeEntryPageResult myList = service.getMyList(userId, null, 0, 20);
        assertThat(myList.content().getFirst().includeNotes()).isTrue();

        service.deleteEntry(userId, animeId);
        verify(entryRepositoryPort).deleteByUserIdAndAnimeId(userId, animeId);
    }

    @Test
    void getMyListAndUserListPropagateNormalizedGenreAndQueryFilters() {
        UUID ownerId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = sampleAnime(animeId, 28);
        AnimeEntry entry = AnimeEntry.create(
                UUID.randomUUID(), ownerId, anime, WatchStatus.WATCHING, null, "Note", NOW
        );

        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(entryRepositoryPort.findByUserId(ownerId, WatchStatus.WATCHING, "Fantasy", "Frieren", 0, 20))
                .thenReturn(new EntryPage(List.of(entry), 1, 1));

        AnimeEntryPageResult myFiltered = service.getMyList(
                ownerId, WatchStatus.WATCHING, " Fantasy ", " Frieren ", 0, 20
        );
        assertThat(myFiltered.content()).hasSize(1);
        assertThat(myFiltered.content().getFirst().includeNotes()).isTrue();

        User owner = User.createPendingOnboarding(ownerId, "ren@example.com", NOW);
        owner.completeOnboarding("Ren02");
        owner.updateProfile(false, null, Visibility.PUBLIC, Visibility.PUBLIC);
        when(userRepositoryPort.findByUsernameIgnoreCase("Ren02")).thenReturn(Optional.of(owner));
        when(socialRelationLookupPort.isBlockedInEitherDirection(viewerId, ownerId)).thenReturn(false);
        when(socialRelationLookupPort.areAcceptedFriends(viewerId, ownerId)).thenReturn(false);
        when(entryRepositoryPort.findByUserId(ownerId, null, "Sci-Fi", null, 0, 20))
                .thenReturn(new EntryPage(List.of(entry), 1, 1));

        AnimeEntryPageResult otherFiltered = service.getUserList(
                viewerId, "Ren02", null, "Sci-Fi", "   ", 0, 20
        );
        assertThat(otherFiltered.content()).hasSize(1);
        assertThat(otherFiltered.content().getFirst().includeNotes()).isTrue();
    }

    @Test
    void getPublicProfileAggregatesStatsRespectsPrivacyAndSilentBlocks() {
        UUID ownerId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        Anime anime1 = sampleAnime(UUID.randomUUID(), 12);
        Anime anime2 = sampleAnime(UUID.randomUUID(), 24);
        Anime anime3 = sampleAnime(UUID.randomUUID(), 12);

        AnimeEntry completedEntry = AnimeEntry.create(
                UUID.randomUUID(), ownerId, anime1, WatchStatus.COMPLETED, 9, null, NOW
        );
        AnimeEntry watchingEntry = AnimeEntry.create(
                UUID.randomUUID(), ownerId, anime2, WatchStatus.WATCHING, 8, null, NOW
        );
        watchingEntry.applyProgress(anime2, ProgressMode.SET, 10, NOW);
        AnimeEntry planningEntry = AnimeEntry.create(
                UUID.randomUUID(), ownerId, anime3, WatchStatus.PLANNING, null, null, NOW
        );

        User owner = User.createPendingOnboarding(ownerId, "ren@example.com", NOW);
        owner.completeOnboarding("Ren01");
        owner.updateProfile(true, "Sci-fi fan", Visibility.PUBLIC, Visibility.PRIVATE);

        when(userRepositoryPort.findByUsernameIgnoreCase("Ren01")).thenReturn(Optional.of(owner));
        when(socialRelationLookupPort.isBlockedInEitherDirection(viewerId, ownerId)).thenReturn(false);
        when(entryRepositoryPort.findAllByUserId(ownerId))
                .thenReturn(List.of(completedEntry, watchingEntry, planningEntry));

        PublicUserProfileView publicProfile = service.getPublicProfile(viewerId, "Ren01");
        assertThat(publicProfile.username()).isEqualTo("Ren01");
        assertThat(publicProfile.bio()).isEqualTo("Sci-fi fan");
        assertThat(publicProfile.stats().totalEntries()).isEqualTo(3);
        assertThat(publicProfile.stats().completedCount()).isEqualTo(1);
        assertThat(publicProfile.stats().watchingCount()).isEqualTo(1);
        assertThat(publicProfile.stats().planningCount()).isEqualTo(1);
        assertThat(publicProfile.stats().totalEpisodesWatched()).isEqualTo(22);
        assertThat(publicProfile.stats().meanScore()).isEqualByComparingTo("8.50");

        // PRIVATE list hides stats from non-owner (RN-024)
        owner.updateProfile(false, null, Visibility.PRIVATE, Visibility.PRIVATE);
        PublicUserProfileView privateProfile = service.getPublicProfile(viewerId, "Ren01");
        assertThat(privateProfile.stats().totalEntries()).isZero();
        assertThat(privateProfile.stats().meanScore()).isNull();

        // Blocked user gets silent 404 (RN-031)
        when(socialRelationLookupPort.isBlockedInEitherDirection(viewerId, ownerId)).thenReturn(true);
        assertThatThrownBy(() -> service.getPublicProfile(viewerId, "Ren01"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");
    }

    private Anime sampleAnime(UUID id, int totalEpisodes) {
        return new Anime(
                id, "Frieren", AnimeFormat.TV, totalEpisodes, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of(), List.of(), null, null
        );
    }
}
