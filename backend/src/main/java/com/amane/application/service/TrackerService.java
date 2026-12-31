package com.amane.application.service;

import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.ProfileSocialRelationship;
import com.amane.domain.model.ProgressMode;
import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.policy.AffinityCompatibilityCalculator;
import com.amane.domain.policy.AffinityCompatibilityCalculator.CompatibilityResult;
import com.amane.domain.policy.PrivacyPolicy;
import com.amane.domain.policy.ProfileAnalyticsCalculator;
import com.amane.domain.policy.ProfileAnalyticsCalculator.EntryAnime;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase;
import com.amane.domain.port.in.tracker.DeleteAnimeEntryUseCase;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase;
import com.amane.domain.port.in.tracker.GetUserAnimeListUseCase;
import com.amane.domain.port.in.tracker.ManageRewatchUseCase;
import com.amane.domain.port.in.tracker.UpdateEpisodeProgressUseCase;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.AnimeEntryRepositoryPort.EntryPage;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.SocialRelationLookupPort.ActiveFriendship;
import com.amane.domain.port.out.UserFavoriteAnimeRepositoryPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Application service orchestrating personal anime tracking, optimistic locking retries on +1,
 * rewatch lifecycle, and privacy-enforced list viewing (F-TRK-002..007, RN-001..004, RN-011, RN-024..028, RN-035, RN-039..042).
 */
@Service
public class TrackerService implements
        AddAnimeToListUseCase,
        UpdateEpisodeProgressUseCase,
        ManageRewatchUseCase,
        DeleteAnimeEntryUseCase,
        GetUserAnimeListUseCase,
        GetPublicUserProfileUseCase {

    private static final int MAX_OPTIMISTIC_LOCK_RETRIES = 2;

    private static final int MAX_RECENT_ACTIVITY = 5;

    private final AnimeEntryRepositoryPort entryRepositoryPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final UserRepositoryPort userRepositoryPort;
    private final SocialRelationLookupPort socialRelationLookupPort;
    private final UserFavoriteAnimeRepositoryPort userFavoriteAnimeRepositoryPort;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;
    private final TransactionOperations transactionOperations;
    private final PrivacyPolicy privacyPolicy = new PrivacyPolicy();
    private final ProfileAnalyticsCalculator profileAnalyticsCalculator = new ProfileAnalyticsCalculator();
    private final AffinityCompatibilityCalculator affinityCompatibilityCalculator = new AffinityCompatibilityCalculator();

    public TrackerService(
            AnimeEntryRepositoryPort entryRepositoryPort,
            AnimeRepositoryPort animeRepositoryPort,
            UserRepositoryPort userRepositoryPort,
            SocialRelationLookupPort socialRelationLookupPort,
            UserFavoriteAnimeRepositoryPort userFavoriteAnimeRepositoryPort,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort,
            TransactionOperations transactionOperations
    ) {
        this.entryRepositoryPort = entryRepositoryPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.userRepositoryPort = userRepositoryPort;
        this.socialRelationLookupPort = socialRelationLookupPort;
        this.userFavoriteAnimeRepositoryPort = userFavoriteAnimeRepositoryPort;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
        this.transactionOperations = transactionOperations;
    }

    @Override
    @Transactional
    public TrackedAnimeEntry addAnime(UUID userId, AddAnimeCommand command) {
        Anime anime = loadAnimeOrThrow(command.animeId());
        if (entryRepositoryPort.existsByUserIdAndAnimeId(userId, command.animeId())) {
            throw new ConflictException(
                    "DUPLICATE_ANIME_ENTRY",
                    "This anime is already registered in your personal list (RN-001)."
            );
        }
        AnimeEntry entry = AnimeEntry.create(
                idGeneratorPort.nextId(),
                userId,
                anime,
                command.status(),
                command.score(),
                command.notes(),
                clockPort.nowUtc()
        );
        AnimeEntry saved = entryRepositoryPort.save(entry);
        return new TrackedAnimeEntry(saved, anime, true);
    }

    @Override
    public TrackedAnimeEntry updateEntry(UUID userId, UUID animeId, UpdateEntryCommand command) {
        return executeWithOptimisticLockRetry(() -> {
            Anime anime = loadAnimeOrThrow(animeId);
            AnimeEntry entry = loadEntryOrThrow(userId, animeId);
            entry.updateDetails(
                    anime,
                    command.status(),
                    command.updateScore(),
                    command.score(),
                    command.updateNotes(),
                    command.notes(),
                    clockPort.nowUtc()
            );
            AnimeEntry saved = entryRepositoryPort.save(entry);
            return new TrackedAnimeEntry(saved, anime, true);
        });
    }

    @Override
    public TrackedAnimeEntry updateProgress(UUID userId, UUID animeId, ProgressMode mode, Integer episodesWatched) {
        return executeWithOptimisticLockRetry(() -> {
            Anime anime = loadAnimeOrThrow(animeId);
            AnimeEntry entry = loadEntryOrThrow(userId, animeId);
            entry.applyProgress(anime, mode, episodesWatched, clockPort.nowUtc());
            AnimeEntry saved = entryRepositoryPort.save(entry);
            return new TrackedAnimeEntry(saved, anime, true);
        });
    }

    @Override
    @Transactional
    public TrackedAnimeEntry startRewatch(UUID userId, UUID animeId) {
        Anime anime = loadAnimeOrThrow(animeId);
        AnimeEntry entry = loadEntryOrThrow(userId, animeId);
        entry.startRewatch(anime, clockPort.nowUtc());
        AnimeEntry saved = entryRepositoryPort.save(entry);
        return new TrackedAnimeEntry(saved, anime, true);
    }

    @Override
    @Transactional
    public TrackedAnimeEntry cancelRewatch(UUID userId, UUID animeId) {
        Anime anime = loadAnimeOrThrow(animeId);
        AnimeEntry entry = loadEntryOrThrow(userId, animeId);
        entry.cancelRewatch(anime, clockPort.nowUtc());
        AnimeEntry saved = entryRepositoryPort.save(entry);
        return new TrackedAnimeEntry(saved, anime, true);
    }

    @Override
    @Transactional
    public void deleteEntry(UUID userId, UUID animeId) {
        loadEntryOrThrow(userId, animeId);
        entryRepositoryPort.deleteByUserIdAndAnimeId(userId, animeId);
    }

    @Override
    @Transactional(readOnly = true)
    public AnimeEntryPageResult getMyList(UUID userId, WatchStatus status, int page, int size) {
        return getMyList(userId, status, null, null, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public AnimeEntryPageResult getMyList(
            UUID userId,
            WatchStatus status,
            String genre,
            String query,
            int page,
            int size
    ) {
        return loadEntriesPage(
                userId,
                status,
                normalizeFilter(genre),
                normalizeFilter(query),
                page,
                size,
                true
        );
    }

    @Override
    @Transactional(readOnly = true)
    public AnimeEntryPageResult getUserList(
            UUID viewerId,
            String targetUsername,
            WatchStatus status,
            int page,
            int size
    ) {
        return getUserList(viewerId, targetUsername, status, null, null, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public AnimeEntryPageResult getUserList(
            UUID viewerId,
            String targetUsername,
            WatchStatus status,
            String genre,
            String query,
            int page,
            int size
    ) {
        User owner = userRepositoryPort.findByUsernameIgnoreCase(targetUsername).orElse(null);
        boolean blocked = owner != null
                && !viewerId.equals(owner.getId())
                && socialRelationLookupPort.isBlockedInEitherDirection(viewerId, owner.getId());
        boolean friends = owner != null
                && !viewerId.equals(owner.getId())
                && socialRelationLookupPort.areAcceptedFriends(viewerId, owner.getId());

        boolean includeNotes = privacyPolicy.evaluateListAndNotesAccess(viewerId, owner, blocked, friends);
        return loadEntriesPage(
                owner.getId(),
                status,
                normalizeFilter(genre),
                normalizeFilter(query),
                page,
                size,
                includeNotes
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PublicUserProfileView getPublicProfile(UUID viewerId, String targetUsername) {
        User owner = userRepositoryPort.findByUsernameIgnoreCase(targetUsername).orElse(null);
        boolean blocked = owner != null
                && !viewerId.equals(owner.getId())
                && socialRelationLookupPort.isBlockedInEitherDirection(viewerId, owner.getId());
        if (owner == null || owner.getAccountStatus() != AccountStatus.ACTIVE || blocked) {
            throw new ResourceNotFoundException("USER_NOT_FOUND", "User not found.");
        }

        boolean isSelf = viewerId.equals(owner.getId());
        Optional<ActiveFriendship> activeFriendship = isSelf
                ? Optional.empty()
                : socialRelationLookupPort.findActiveFriendshipBetween(viewerId, owner.getId());
        ProfileSocialRelationship relationship = isSelf
                ? ProfileSocialRelationship.SELF
                : resolveRelationship(viewerId, activeFriendship);
        UUID friendshipId = resolveActiveFriendshipId(relationship, activeFriendship);

        boolean canViewContent = isSelf
                || owner.getListVisibility() == Visibility.PUBLIC
                || (owner.getListVisibility() == Visibility.FRIENDS_ONLY && relationship == ProfileSocialRelationship.FRIENDS);

        if (!canViewContent) {
            return new PublicUserProfileView(
                    owner.getUsername(),
                    owner.getBio(),
                    owner.getListVisibility(),
                    owner.getCreatedAt(),
                    false,
                    UserTrackerStatsView.empty(),
                    List.of(),
                    List.of(),
                    new ProfileSocialContextView(relationship, friendshipId, null, 0)
            );
        }

        List<AnimeEntry> ownerEntries = safeList(entryRepositoryPort.findAllByUserId(owner.getId()));
        Map<UUID, Anime> ownerAnimes = loadAnimes(ownerEntries);
        List<EntryAnime> ownerPairs = pairEntries(ownerEntries, ownerAnimes);
        UserTrackerStatsView stats = profileAnalyticsCalculator.calculate(ownerPairs);

        List<Anime> favorites = safeList(userFavoriteAnimeRepositoryPort.findFavoriteAnimesByUserId(owner.getId()));
        List<ProfileRecentActivityView> recentActivity = ownerEntries.stream()
                .filter(entry -> ownerAnimes.containsKey(entry.getAnimeId()))
                .sorted(Comparator.comparing(AnimeEntry::getUpdatedAt).reversed())
                .limit(MAX_RECENT_ACTIVITY)
                .map(entry -> new ProfileRecentActivityView(
                        ownerAnimes.get(entry.getAnimeId()),
                        entry.getStatus(),
                        entry.getEpisodesWatched(),
                        entry.getRewatchCount(),
                        entry.getScore(),
                        entry.getUpdatedAt()
                ))
                .toList();

        Integer compatibilityPercent = null;
        int sharedAnimesCount = 0;
        if (!isSelf) {
            List<AnimeEntry> viewerEntries = safeList(entryRepositoryPort.findAllByUserId(viewerId));
            Map<UUID, Anime> viewerAnimes = loadAnimes(viewerEntries);
            CompatibilityResult compatibility = affinityCompatibilityCalculator.calculate(
                    pairEntries(viewerEntries, viewerAnimes),
                    ownerPairs
            );
            compatibilityPercent = compatibility.compatibilityPercent();
            sharedAnimesCount = compatibility.sharedAnimesCount();
        }

        return new PublicUserProfileView(
                owner.getUsername(),
                owner.getBio(),
                owner.getListVisibility(),
                owner.getCreatedAt(),
                true,
                stats,
                favorites,
                recentActivity,
                new ProfileSocialContextView(relationship, friendshipId, compatibilityPercent, sharedAnimesCount)
        );
    }

    private ProfileSocialRelationship resolveRelationship(UUID viewerId, Optional<ActiveFriendship> active) {
        if (active.isEmpty()) {
            return ProfileSocialRelationship.NONE;
        }
        ActiveFriendship friendship = active.get();
        if (friendship.status() == FriendshipStatus.ACCEPTED) {
            return ProfileSocialRelationship.FRIENDS;
        }
        if (friendship.status() == FriendshipStatus.PENDING && viewerId.equals(friendship.requesterId())) {
            return ProfileSocialRelationship.PENDING_OUTGOING;
        }
        if (friendship.status() == FriendshipStatus.PENDING && viewerId.equals(friendship.addresseeId())) {
            return ProfileSocialRelationship.PENDING_INCOMING;
        }
        return ProfileSocialRelationship.NONE;
    }

    private UUID resolveActiveFriendshipId(ProfileSocialRelationship relationship, Optional<ActiveFriendship> active) {
        if (relationship == ProfileSocialRelationship.SELF || relationship == ProfileSocialRelationship.NONE) {
            return null;
        }
        return active.map(ActiveFriendship::id).orElse(null);
    }

    private Map<UUID, Anime> loadAnimes(List<AnimeEntry> entries) {
        Set<UUID> animeIds = new LinkedHashSet<>();
        for (AnimeEntry entry : entries) {
            animeIds.add(entry.getAnimeId());
        }
        if (animeIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Anime> loaded = animeRepositoryPort.findByIds(animeIds);
        return loaded == null ? Map.of() : loaded;
    }

    private List<EntryAnime> pairEntries(List<AnimeEntry> entries, Map<UUID, Anime> animes) {
        List<EntryAnime> pairs = new ArrayList<>(entries.size());
        for (AnimeEntry entry : entries) {
            Anime anime = animes.get(entry.getAnimeId());
            if (anime != null) {
                pairs.add(new EntryAnime(entry, anime));
            }
        }
        return pairs;
    }

    private static <T> List<T> safeList(List<T> list) {
        return list == null ? List.of() : list;
    }

    private <T> T executeWithOptimisticLockRetry(Supplier<T> action) {
        for (int attempt = 0; attempt <= MAX_OPTIMISTIC_LOCK_RETRIES; attempt++) {
            try {
                return transactionOperations.execute(status -> action.get());
            } catch (OptimisticLockingFailureException ex) {
                if (attempt == MAX_OPTIMISTIC_LOCK_RETRIES) {
                    throw new ConflictException(
                            "CONCURRENT_UPDATE",
                            "This anime entry was modified concurrently. Please retry."
                    );
                }
            }
        }
        throw new ConflictException("CONCURRENT_UPDATE", "Concurrent update conflict.");
    }

    private AnimeEntryPageResult loadEntriesPage(
            UUID ownerId,
            WatchStatus status,
            String genre,
            String query,
            int page,
            int size,
            boolean includeNotes
    ) {
        EntryPage entryPage = entryRepositoryPort.findByUserId(ownerId, status, genre, query, page, size);
        List<TrackedAnimeEntry> hydrated = entryPage.content().stream()
                .map(entry -> new TrackedAnimeEntry(entry, loadAnimeOrThrow(entry.getAnimeId()), includeNotes))
                .toList();
        return new AnimeEntryPageResult(
                hydrated,
                page,
                size,
                entryPage.totalElements(),
                entryPage.totalPages()
        );
    }

    private static String normalizeFilter(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private Anime loadAnimeOrThrow(UUID animeId) {
        return animeRepositoryPort.findById(animeId)
                .orElseThrow(() -> new ResourceNotFoundException("ANIME_NOT_FOUND", "Anime not found: " + animeId));
    }

    private AnimeEntry loadEntryOrThrow(UUID userId, UUID animeId) {
        return entryRepositoryPort.findByUserIdAndAnimeId(userId, animeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ANIME_ENTRY_NOT_FOUND",
                        "Anime entry not found in personal list: " + animeId
                ));
    }
}
