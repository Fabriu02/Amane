package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.User;
import com.amane.domain.model.UserDataExport;
import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import com.amane.domain.model.UserIdentity;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.auth.CompleteOnboardingUseCase.CompleteOnboardingCommand;
import com.amane.domain.port.in.auth.UpdatePrivacySettingsUseCase.UpdateProfileCommand;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.NotificationPreferencesRepositoryPort;
import com.amane.domain.port.out.UserExportDataPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T20:00:00Z");

    private UserRepositoryPort userRepositoryPort;
    private NotificationPreferencesRepositoryPort preferencesRepositoryPort;
    private UserExportDataPort userExportDataPort;
    private IdGeneratorPort idGeneratorPort;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepositoryPort = mock(UserRepositoryPort.class);
        preferencesRepositoryPort = mock(NotificationPreferencesRepositoryPort.class);
        userExportDataPort = mock(UserExportDataPort.class);
        idGeneratorPort = mock(IdGeneratorPort.class);
        ClockPort clockPort = () -> NOW;
        authService = new AuthService(
                userRepositoryPort,
                preferencesRepositoryPort,
                userExportDataPort,
                idGeneratorPort,
                clockPort
        );
    }

    @Test
    void authenticateOrProvisionCreatesPendingOnboardingUserAndDefaultOptOutPrefs() {
        UUID userId = UUID.randomUUID();
        UUID identityId = UUID.randomUUID();
        when(userRepositoryPort.findByIdentity("google", "sub-123")).thenReturn(Optional.empty());
        when(idGeneratorPort.nextId()).thenReturn(userId, identityId);
        when(userRepositoryPort.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepositoryPort.saveIdentity(any(UserIdentity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(preferencesRepositoryPort.save(any(NotificationPreferences.class))).thenAnswer(inv -> inv.getArgument(0));

        User provisioned = authService.authenticateOrProvision("google", "sub-123", "sakura@example.com");

        assertThat(provisioned.getId()).isEqualTo(userId);
        assertThat(provisioned.getAccountStatus()).isEqualTo(AccountStatus.PENDING_ONBOARDING);

        ArgumentCaptor<NotificationPreferences> prefsCaptor = ArgumentCaptor.forClass(NotificationPreferences.class);
        verify(preferencesRepositoryPort).save(prefsCaptor.capture());
        assertThat(prefsCaptor.getValue().emailRecommendations()).isFalse();
        assertThat(prefsCaptor.getValue().emailFriendRequests()).isFalse();
        assertThat(prefsCaptor.getValue().emailSequels()).isFalse();
    }

    @Test
    void authenticateOrProvisionUpdatesLastLoginForActiveUserAndRejectsDeleted() {
        User active = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW.minusSeconds(3600));
        active.completeOnboarding("Sakura01");
        when(userRepositoryPort.findByIdentity("discord", "disc-1")).thenReturn(Optional.of(active));
        when(userRepositoryPort.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User result = authService.authenticateOrProvision("discord", "disc-1", "sakura@example.com");
        assertThat(result.getLastLoginAt()).isEqualTo(NOW);

        User deleted = User.createPendingOnboarding(UUID.randomUUID(), "old@example.com", NOW.minusSeconds(3600));
        deleted.completeOnboarding("OldUser");
        deleted.requestDeletion("OldUser", NOW.minusSeconds(3600));
        deleted.anonymizeForGdpr();
        when(userRepositoryPort.findByIdentity("discord", "disc-del")).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> authService.authenticateOrProvision("discord", "disc-del", "old@example.com"))
                .isInstanceOf(AccessDeniedDomainException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCOUNT_DELETED");
    }

    @Test
    void completeOnboardingActivatesUserAndSavesOptInPreferences() {
        UUID userId = UUID.randomUUID();
        User pending = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(pending));
        when(userRepositoryPort.existsByUsernameIgnoreCase("Sakura01")).thenReturn(false);
        when(userRepositoryPort.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(preferencesRepositoryPort.save(any(NotificationPreferences.class))).thenAnswer(inv -> inv.getArgument(0));

        User activated = authService.completeOnboarding(
                userId,
                new CompleteOnboardingCommand("Sakura01", true, false, null)
        );

        assertThat(activated.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(activated.getUsername()).isEqualTo("Sakura01");

        ArgumentCaptor<NotificationPreferences> prefsCaptor = ArgumentCaptor.forClass(NotificationPreferences.class);
        verify(preferencesRepositoryPort).save(prefsCaptor.capture());
        assertThat(prefsCaptor.getValue().emailRecommendations()).isTrue();
        assertThat(prefsCaptor.getValue().emailFriendRequests()).isFalse();
        assertThat(prefsCaptor.getValue().emailSequels()).isFalse();
    }

    @Test
    void completeOnboardingThrowsConflictWhenUsernameAlreadyTaken() {
        UUID userId = UUID.randomUUID();
        User pending = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(pending));
        when(userRepositoryPort.existsByUsernameIgnoreCase("Sakura01")).thenReturn(true);

        assertThatThrownBy(() -> authService.completeOnboarding(
                userId,
                new CompleteOnboardingCommand("Sakura01", false, false, false)
        ))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USERNAME_ALREADY_TAKEN");

        verify(userRepositoryPort, never()).save(any());
    }

    @Test
    void updateProfileDeletionReactivationAndExportWorkEndToEnd() {
        UUID userId = UUID.randomUUID();
        User user = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        user.completeOnboarding("Sakura01");
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(user));
        when(userRepositoryPort.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User updated = authService.updateProfileAndPrivacy(
                userId,
                new UpdateProfileCommand(true, "Anime lover", Visibility.FRIENDS_ONLY, Visibility.PUBLIC)
        );
        assertThat(updated.getBio()).isEqualTo("Anime lover");
        assertThat(updated.getListVisibility()).isEqualTo(Visibility.FRIENDS_ONLY);

        ExportedAnimeEntry entry = new ExportedAnimeEntry(
                UUID.randomUUID(),
                "Sousou no Frieren",
                new ExternalIds("154587", "52991"),
                WatchStatus.COMPLETED,
                28,
                1,
                10,
                "Masterpiece",
                NOW
        );
        when(preferencesRepositoryPort.findByUserId(userId)).thenReturn(Optional.empty());
        when(userExportDataPort.findExportEntriesByUserId(userId)).thenReturn(List.of(entry));
        when(userExportDataPort.findExportFavoritesByUserId(userId)).thenReturn(List.of(
                new UserDataExport.ExportedFavoriteAnimeItem(1, entry.animeId(), "Sousou no Frieren", entry.externalIds())
        ));
        when(userExportDataPort.findExportEpisodeRatingsByUserId(userId)).thenReturn(List.of(
                new UserDataExport.ExportedEpisodeRating(entry.animeId(), "Sousou no Frieren", 2, 9, NOW)
        ));

        UserDataExport export = authService.exportUserData(userId);
        assertThat(export.exportedAt()).isEqualTo(NOW);
        assertThat(export.list()).hasSize(1);
        assertThat(export.list().getFirst().externalIds().malId()).isEqualTo("52991");
        assertThat(export.favorites()).hasSize(1);
        assertThat(export.favorites().getFirst().displayOrder()).isEqualTo(1);
        assertThat(export.favorites().getFirst().animeId()).isEqualTo(entry.animeId());
        assertThat(export.episodeRatings()).hasSize(1);
        assertThat(export.episodeRatings().getFirst().episodeNumber()).isEqualTo(2);
        assertThat(export.episodeRatings().getFirst().score()).isEqualTo(9);

        User pendingDeletion = authService.requestDeletion(userId, "Sakura01");
        assertThat(pendingDeletion.getAccountStatus()).isEqualTo(AccountStatus.PENDING_DELETION);

        // Non-active user cannot export
        assertThatThrownBy(() -> authService.exportUserData(userId))
                .isInstanceOf(AccessDeniedDomainException.class);

        User reactivated = authService.reactivateAccount(userId);
        assertThat(reactivated.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void getUserByIdThrowsNotFoundWhenMissing() {
        UUID missingId = UUID.randomUUID();
        when(userRepositoryPort.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.getUserById(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");
    }

    @Test
    void findUserByIdentityDelegatesToUserRepository() {
        User discordLinked = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW);
        when(userRepositoryPort.findByIdentity("discord", "123456789012345678"))
                .thenReturn(Optional.of(discordLinked));

        assertThat(authService.findUserByIdentity("discord", "123456789012345678"))
                .contains(discordLinked);
        assertThat(authService.findUserByIdentity("discord", "missing")).isEmpty();
    }
}
