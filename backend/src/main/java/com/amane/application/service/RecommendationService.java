package com.amane.application.service;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.QuotaExceededException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.Recommendation;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.User;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.social.ManageRecommendationUseCase;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.RecommendationRepositoryPort;
import com.amane.domain.port.out.RecommendationRepositoryPort.RecommendationPage;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates direct friend-to-friend anime recommendations, quotas, and inbox resolution
 * (F-SOC-002..003, RN-005..009, RN-017, RN-033).
 */
@Service
public class RecommendationService implements ManageRecommendationUseCase {

    public static final int MAX_PENDING_PER_FRIEND = 15;
    public static final int MAX_DAILY_RECOMMENDATIONS = 60;

    private final UserRepositoryPort userRepositoryPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final AnimeEntryRepositoryPort animeEntryRepositoryPort;
    private final RecommendationRepositoryPort recommendationRepositoryPort;
    private final SocialRelationLookupPort socialRelationLookupPort;
    private final NotificationService notificationService;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;

    public RecommendationService(
            UserRepositoryPort userRepositoryPort,
            AnimeRepositoryPort animeRepositoryPort,
            AnimeEntryRepositoryPort animeEntryRepositoryPort,
            RecommendationRepositoryPort recommendationRepositoryPort,
            SocialRelationLookupPort socialRelationLookupPort,
            NotificationService notificationService,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort
    ) {
        this.userRepositoryPort = userRepositoryPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.animeEntryRepositoryPort = animeEntryRepositoryPort;
        this.recommendationRepositoryPort = recommendationRepositoryPort;
        this.socialRelationLookupPort = socialRelationLookupPort;
        this.notificationService = notificationService;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
    }

    @Override
    @Transactional
    public RecommendationView sendRecommendation(UUID senderId, SendRecommendationCommand command) {
        User sender = loadUserOrThrow(senderId);
        User recipient = userRepositoryPort.findByUsernameIgnoreCase(command.recipientUsername())
                .filter(u -> u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Recipient user not found."));

        if (senderId.equals(recipient.getId())) {
            throw new DomainRuleViolationException(
                    "SELF_RECOMMENDATION_NOT_ALLOWED",
                    "You cannot recommend an anime to yourself (RN-006)."
            );
        }
        if (socialRelationLookupPort.isBlockedInEitherDirection(senderId, recipient.getId())) {
            throw new ResourceNotFoundException("USER_NOT_FOUND", "Recipient user not found.");
        }
        if (!socialRelationLookupPort.areAcceptedFriends(senderId, recipient.getId())) {
            throw new AccessDeniedDomainException(
                    "FRIENDSHIP_REQUIRED",
                    "You can only recommend animes to accepted friends (RN-005)."
            );
        }

        Anime anime = loadAnimeOrThrow(command.animeId());

        // RN-007: check recipient's existing list entry
        Optional<AnimeEntry> recipientEntry = animeEntryRepositoryPort.findByUserIdAndAnimeId(
                recipient.getId(),
                anime.id()
        );
        if (recipientEntry.isPresent()) {
            WatchStatus existingStatus = recipientEntry.get().getStatus();
            if (existingStatus == WatchStatus.WATCHING || existingStatus == WatchStatus.COMPLETED) {
                throw new DomainRuleViolationException(
                        "RECIPIENT_ALREADY_WATCHING_OR_COMPLETED",
                        "Your friend is already watching or has completed this anime (RN-007)."
                );
            }
            if (existingStatus == WatchStatus.DROPPED && !command.confirmIfDropped()) {
                throw new DomainRuleViolationException(
                        "RECIPIENT_DROPPED_CONFIRMATION_REQUIRED",
                        "Your friend previously dropped this anime. Confirm explicitly to proceed (RN-007)."
                );
            }
        }

        // RN-008: no duplicate PENDING recommendation for same recipient + anime
        if (recommendationRepositoryPort.existsPendingForRecipientAndAnime(recipient.getId(), anime.id())) {
            throw new ConflictException(
                    "DUPLICATE_PENDING_RECOMMENDATION",
                    "There is already a pending recommendation for this anime in your friend's inbox (RN-008)."
            );
        }

        // RN-033: 15 pending per friend + 60 per rolling 24h UTC
        Instant now = clockPort.nowUtc();
        if (recommendationRepositoryPort.countPendingFromSenderToRecipient(senderId, recipient.getId()) >= MAX_PENDING_PER_FRIEND) {
            throw new QuotaExceededException(
                    "RECOMMENDATION_PER_FRIEND_QUOTA_EXCEEDED",
                    "Maximum of 15 pending recommendations per friend reached (RN-033).",
                    3600
            );
        }
        if (recommendationRepositoryPort.countSentSince(senderId, now.minus(24, ChronoUnit.HOURS)) >= MAX_DAILY_RECOMMENDATIONS) {
            throw new QuotaExceededException(
                    "RECOMMENDATION_DAILY_QUOTA_EXCEEDED",
                    "Maximum of 60 recommendations in a 24-hour rolling window reached (RN-033).",
                    3600
            );
        }

        Recommendation saved = recommendationRepositoryPort.save(
                Recommendation.createPending(
                        idGeneratorPort.nextId(),
                        senderId,
                        recipient.getId(),
                        anime.id(),
                        command.reason(),
                        now
                )
        );
        notificationService.notifyUser(
                recipient.getId(),
                NotificationType.RECOMMENDATION_RECEIVED,
                "Nueva recomendación de anime",
                sender.getUsername() + " te recomendó " + anime.canonicalTitle(),
                "/buzon"
        );
        return new RecommendationView(
                saved.getId(),
                sender.getUsername(),
                recipient.getUsername(),
                anime,
                saved.getReason(),
                saved.getStatus(),
                saved.getSentAt()
        );
    }

    @Override
    @Transactional
    public RecommendationView acceptRecommendation(UUID recipientId, UUID recommendationId, WatchStatus targetStatus) {
        WatchStatus desiredStatus = targetStatus == null ? WatchStatus.PLANNING : targetStatus;
        if (desiredStatus != WatchStatus.PLANNING && desiredStatus != WatchStatus.WATCHING) {
            throw new DomainRuleViolationException(
                    "INVALID_TARGET_STATUS",
                    "Accepted recommendations can only transition an entry to PLANNING or WATCHING (RN-009)."
            );
        }

        Recommendation rec = loadRecommendationOrThrow(recommendationId);
        Instant now = clockPort.nowUtc();
        rec.accept(recipientId, now);
        Recommendation saved = recommendationRepositoryPort.save(rec);

        Anime anime = loadAnimeOrThrow(saved.getAnimeId());

        // RN-009 & RN-001: synchronize personal list without duplicating
        Optional<AnimeEntry> existingOpt = animeEntryRepositoryPort.findByUserIdAndAnimeId(recipientId, anime.id());
        if (existingOpt.isEmpty()) {
            AnimeEntry created = AnimeEntry.create(
                    idGeneratorPort.nextId(),
                    recipientId,
                    anime,
                    WatchStatus.PLANNING,
                    null,
                    null,
                    now
            );
            animeEntryRepositoryPort.save(created);
        } else {
            AnimeEntry existing = existingOpt.get();
            if (existing.getStatus() == WatchStatus.ON_HOLD || existing.getStatus() == WatchStatus.DROPPED) {
                existing.updateDetails(anime, desiredStatus, false, null, false, null, now);
                animeEntryRepositoryPort.save(existing);
            }
        }

        return toView(saved, anime);
    }

    @Override
    @Transactional
    public void dismissRecommendation(UUID recipientId, UUID recommendationId) {
        Recommendation rec = loadRecommendationOrThrow(recommendationId);
        rec.dismiss(recipientId, clockPort.nowUtc());
        recommendationRepositoryPort.save(rec);
    }

    @Override
    @Transactional(readOnly = true)
    public RecommendationPageResult getInbox(
            UUID userId,
            RecommendationDirection direction,
            RecommendationStatus status,
            int page,
            int size
    ) {
        RecommendationDirection effectiveDirection = direction == null ? RecommendationDirection.RECEIVED : direction;
        RecommendationPage result = recommendationRepositoryPort.findInbox(userId, effectiveDirection, status, page, size);
        List<RecommendationView> views = result.content().stream()
                .map(rec -> toView(rec, loadAnimeOrThrow(rec.getAnimeId())))
                .toList();
        return new RecommendationPageResult(views, page, size, result.totalElements(), result.totalPages());
    }

    private RecommendationView toView(Recommendation rec, Anime anime) {
        String senderUsername = rec.getSenderId() == null
                ? null
                : userRepositoryPort.findById(rec.getSenderId()).map(User::getUsername).orElse(null);
        String recipientUsername = userRepositoryPort.findById(rec.getRecipientId())
                .map(User::getUsername)
                .orElse("deleted");
        return new RecommendationView(
                rec.getId(),
                senderUsername,
                recipientUsername,
                anime,
                rec.getReason(),
                rec.getStatus(),
                rec.getSentAt()
        );
    }

    private User loadUserOrThrow(UUID userId) {
        return userRepositoryPort.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found."));
    }

    private Anime loadAnimeOrThrow(UUID animeId) {
        return animeRepositoryPort.findById(animeId)
                .orElseThrow(() -> new ResourceNotFoundException("ANIME_NOT_FOUND", "Anime not found: " + animeId));
    }

    private Recommendation loadRecommendationOrThrow(UUID recommendationId) {
        return recommendationRepositoryPort.findById(recommendationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "RECOMMENDATION_NOT_FOUND",
                        "Recommendation not found: " + recommendationId
                ));
    }
}
