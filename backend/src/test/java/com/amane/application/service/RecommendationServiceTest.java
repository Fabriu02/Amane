package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.QuotaExceededException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.Recommendation;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.User;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.social.ManageRecommendationUseCase.SendRecommendationCommand;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.RecommendationRepositoryPort;
import com.amane.domain.port.out.RecommendationRepositoryPort.RecommendationPage;
import com.amane.domain.port.out.SocialRelationLookupPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecommendationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private UserRepositoryPort userRepositoryPort;
    private AnimeRepositoryPort animeRepositoryPort;
    private AnimeEntryRepositoryPort animeEntryRepositoryPort;
    private RecommendationRepositoryPort recommendationRepositoryPort;
    private SocialRelationLookupPort socialRelationLookupPort;
    private NotificationService notificationService;
    private RecommendationService service;

    private User alice;
    private User bob;
    private Anime frieren;

    @BeforeEach
    void setUp() {
        userRepositoryPort = mock(UserRepositoryPort.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        animeEntryRepositoryPort = mock(AnimeEntryRepositoryPort.class);
        recommendationRepositoryPort = mock(RecommendationRepositoryPort.class);
        socialRelationLookupPort = mock(SocialRelationLookupPort.class);
        notificationService = mock(NotificationService.class);
        IdGeneratorPort idGen = UUID::randomUUID;
        ClockPort clock = () -> NOW;

        service = new RecommendationService(
                userRepositoryPort,
                animeRepositoryPort,
                animeEntryRepositoryPort,
                recommendationRepositoryPort,
                socialRelationLookupPort,
                notificationService,
                idGen,
                clock
        );

        alice = activeUser("Alice01");
        bob = activeUser("Bob01");
        frieren = new Anime(
                UUID.randomUUID(), "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of(), List.of(), null, null
        );
        when(userRepositoryPort.findById(alice.getId())).thenReturn(Optional.of(alice));
        when(userRepositoryPort.findById(bob.getId())).thenReturn(Optional.of(bob));
        when(userRepositoryPort.findByUsernameIgnoreCase("Bob01")).thenReturn(Optional.of(bob));
        when(animeRepositoryPort.findById(frieren.id())).thenReturn(Optional.of(frieren));
        when(socialRelationLookupPort.isBlockedInEitherDirection(alice.getId(), bob.getId())).thenReturn(false);
        when(socialRelationLookupPort.areAcceptedFriends(alice.getId(), bob.getId())).thenReturn(true);
    }

    @Test
    void sendRecommendationEnforcesRn005ToRn008AndRn033Quotas() {
        SendRecommendationCommand cmd = new SendRecommendationCommand("Bob01", frieren.id(), "Amazing story and music!", false);

        // RN-005: not friends -> 403
        when(socialRelationLookupPort.areAcceptedFriends(alice.getId(), bob.getId())).thenReturn(false);
        assertThatThrownBy(() -> service.sendRecommendation(alice.getId(), cmd))
                .isInstanceOf(AccessDeniedDomainException.class);
        when(socialRelationLookupPort.areAcceptedFriends(alice.getId(), bob.getId())).thenReturn(true);

        // RN-007: WATCHING/COMPLETED blocked
        when(animeEntryRepositoryPort.findByUserIdAndAnimeId(bob.getId(), frieren.id()))
                .thenReturn(Optional.of(AnimeEntry.create(UUID.randomUUID(), bob.getId(), frieren, WatchStatus.WATCHING, null, null, NOW)));
        assertThatThrownBy(() -> service.sendRecommendation(alice.getId(), cmd))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "RECIPIENT_ALREADY_WATCHING_OR_COMPLETED");

        // RN-007: DROPPED requires confirmIfDropped=true
        when(animeEntryRepositoryPort.findByUserIdAndAnimeId(bob.getId(), frieren.id()))
                .thenReturn(Optional.of(AnimeEntry.create(UUID.randomUUID(), bob.getId(), frieren, WatchStatus.DROPPED, null, null, NOW)));
        assertThatThrownBy(() -> service.sendRecommendation(alice.getId(), cmd))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "RECIPIENT_DROPPED_CONFIRMATION_REQUIRED");

        // RN-008: duplicate PENDING -> 409
        when(animeEntryRepositoryPort.findByUserIdAndAnimeId(bob.getId(), frieren.id())).thenReturn(Optional.empty());
        when(recommendationRepositoryPort.existsPendingForRecipientAndAnime(bob.getId(), frieren.id())).thenReturn(true);
        assertThatThrownBy(() -> service.sendRecommendation(alice.getId(), cmd))
                .isInstanceOf(ConflictException.class);
        when(recommendationRepositoryPort.existsPendingForRecipientAndAnime(bob.getId(), frieren.id())).thenReturn(false);

        // RN-033: 15 pending per friend quota -> 429
        when(recommendationRepositoryPort.countPendingFromSenderToRecipient(alice.getId(), bob.getId())).thenReturn(15L);
        assertThatThrownBy(() -> service.sendRecommendation(alice.getId(), cmd))
                .isInstanceOf(QuotaExceededException.class);
        when(recommendationRepositoryPort.countPendingFromSenderToRecipient(alice.getId(), bob.getId())).thenReturn(0L);

        // Happy path with confirmIfDropped=true
        when(recommendationRepositoryPort.save(any(Recommendation.class))).thenAnswer(inv -> inv.getArgument(0));
        var view = service.sendRecommendation(alice.getId(), new SendRecommendationCommand("Bob01", frieren.id(), "Give it another try!", true));
        assertThat(view.status()).isEqualTo(RecommendationStatus.PENDING);
        verify(notificationService).notifyUser(eq(bob.getId()), eq(NotificationType.RECOMMENDATION_RECEIVED), any(), any(), eq("/buzon"));
    }

    @Test
    void acceptSynchronizesListWithoutDuplicatingAndDismissWorks() {
        Recommendation rec = Recommendation.createPending(
                UUID.randomUUID(), alice.getId(), bob.getId(), frieren.id(), "Must watch masterpiece!", NOW
        );
        when(recommendationRepositoryPort.findById(rec.getId())).thenReturn(Optional.of(rec));
        when(recommendationRepositoryPort.save(any(Recommendation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(animeEntryRepositoryPort.findByUserIdAndAnimeId(bob.getId(), frieren.id())).thenReturn(Optional.empty());
        when(animeEntryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        var accepted = service.acceptRecommendation(bob.getId(), rec.getId(), WatchStatus.PLANNING);
        assertThat(accepted.status()).isEqualTo(RecommendationStatus.ACCEPTED);
        verify(animeEntryRepositoryPort).save(any(AnimeEntry.class));

        // Reactivate DROPPED -> WATCHING (RN-009)
        Recommendation rec2 = Recommendation.createPending(
                UUID.randomUUID(), alice.getId(), bob.getId(), frieren.id(), "Re-watch it now!", NOW
        );
        AnimeEntry dropped = AnimeEntry.create(UUID.randomUUID(), bob.getId(), frieren, WatchStatus.DROPPED, null, null, NOW);
        when(recommendationRepositoryPort.findById(rec2.getId())).thenReturn(Optional.of(rec2));
        when(animeEntryRepositoryPort.findByUserIdAndAnimeId(bob.getId(), frieren.id())).thenReturn(Optional.of(dropped));

        service.acceptRecommendation(bob.getId(), rec2.getId(), WatchStatus.WATCHING);
        assertThat(dropped.getStatus()).isEqualTo(WatchStatus.WATCHING);

        // Dismiss
        Recommendation rec3 = Recommendation.createPending(
                UUID.randomUUID(), alice.getId(), bob.getId(), frieren.id(), "Check this out!", NOW
        );
        when(recommendationRepositoryPort.findById(rec3.getId())).thenReturn(Optional.of(rec3));
        service.dismissRecommendation(bob.getId(), rec3.getId());
        assertThat(rec3.getStatus()).isEqualTo(RecommendationStatus.DISMISSED);

        when(recommendationRepositoryPort.findInbox(bob.getId(), RecommendationDirection.RECEIVED, null, 0, 20))
                .thenReturn(new RecommendationPage(List.of(rec), 1, 1));
        assertThat(service.getInbox(bob.getId(), null, null, 0, 20).content()).hasSize(1);
    }

    private User activeUser(String username) {
        User u = User.createPendingOnboarding(UUID.randomUUID(), username + "@example.com", NOW);
        u.completeOnboarding(username);
        return u;
    }
}
