package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-12-26T18:00:00Z");

    @Test
    void createPendingOnboardingAppliesPrivacyDefaults() {
        UUID id = UUID.randomUUID();
        User user = User.createPendingOnboarding(id, "sakura@example.com", NOW);

        assertThat(user.getId()).isEqualTo(id);
        assertThat(user.getUsername()).isNull();
        assertThat(user.getEmail()).isEqualTo("sakura@example.com");
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.PENDING_ONBOARDING);
        assertThat(user.getListVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(user.getNotesVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(user.getCreatedAt()).isEqualTo(NOW);
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
        assertThat(user.getScheduledDeletionAt()).isNull();
    }

    @Test
    void completeOnboardingTransitionsToActiveWhenUsernameValid() {
        User user = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW);

        user.completeOnboarding("Sakura01");

        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(user.getUsername()).isEqualTo("Sakura01");
    }

    @Test
    void completeOnboardingRejectsInvalidUsernameFormatAndInvalidState() {
        User user = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW);

        assertThatThrownBy(() -> user.completeOnboarding("ab"))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_USERNAME_FORMAT");

        assertThatThrownBy(() -> user.completeOnboarding("sakura_01"))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_USERNAME_FORMAT");

        user.completeOnboarding("Sakura01");

        assertThatThrownBy(() -> user.completeOnboarding("Another01"))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ONBOARDING_ALREADY_COMPLETED");
    }

    @Test
    void updateProfileUpdatesBioAndVisibilitiesAndEnforcesLimits() {
        User user = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW);
        assertThatThrownBy(() -> user.updateProfile(true, "Hello", Visibility.PRIVATE, null))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCOUNT_NOT_ACTIVE");

        user.completeOnboarding("Sakura01");
        user.updateProfile(true, "Mecha fan", Visibility.FRIENDS_ONLY, Visibility.PUBLIC);

        assertThat(user.getBio()).isEqualTo("Mecha fan");
        assertThat(user.getListVisibility()).isEqualTo(Visibility.FRIENDS_ONLY);
        assertThat(user.getNotesVisibility()).isEqualTo(Visibility.PUBLIC);

        // Omitting bio preserves existing bio
        user.updateProfile(false, null, Visibility.PRIVATE, null);
        assertThat(user.getBio()).isEqualTo("Mecha fan");
        assertThat(user.getListVisibility()).isEqualTo(Visibility.PRIVATE);

        // Bio > 250 chars rejected
        String tooLong = "a".repeat(251);
        assertThatThrownBy(() -> user.updateProfile(true, tooLong, null, null))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "BIO_TOO_LONG");
    }

    @Test
    void requestDeletionAndReactivationEnforceGracePeriodAndExactConfirmation() {
        User user = User.createPendingOnboarding(UUID.randomUUID(), "sakura@example.com", NOW);
        user.completeOnboarding("Sakura01");

        assertThatThrownBy(() -> user.requestDeletion("sakura01", NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USERNAME_CONFIRMATION_MISMATCH");

        user.requestDeletion("Sakura01", NOW);
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.PENDING_DELETION);
        assertThat(user.getScheduledDeletionAt()).isEqualTo(NOW.plus(30, ChronoUnit.DAYS));

        // Expired grace period cannot reactivate
        Instant afterGrace = NOW.plus(30, ChronoUnit.DAYS).plusSeconds(1);
        assertThatThrownBy(() -> user.reactivate(afterGrace))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "DELETION_GRACE_PERIOD_EXPIRED");

        // Within grace period reactivates cleanly
        Instant day10 = NOW.plus(10, ChronoUnit.DAYS);
        user.reactivate(day10);
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(user.getScheduledDeletionAt()).isNull();
        assertThat(user.getLastLoginAt()).isEqualTo(day10);

        // Cannot reactivate an already active account
        assertThatThrownBy(() -> user.reactivate(day10))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCOUNT_NOT_PENDING_DELETION");
    }

    @Test
    void anonymizeForGdprScrubsPersonalDataAndGeneratesNonReusableUsername() {
        UUID id = UUID.fromString("01940000-0000-7000-8000-000000000001");
        User user = User.createPendingOnboarding(id, "sakura@example.com", NOW);
        user.completeOnboarding("Sakura01");
        user.updateProfile(true, "Personal bio", Visibility.PUBLIC, Visibility.PRIVATE);

        assertThatThrownBy(user::anonymizeForGdpr)
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCOUNT_NOT_PENDING_DELETION");

        user.requestDeletion("Sakura01", NOW);
        user.anonymizeForGdpr();

        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.DELETED);
        assertThat(user.getEmail()).isNull();
        assertThat(user.getBio()).isNull();
        assertThat(user.getScheduledDeletionAt()).isNull();
        assertThat(user.getUsername()).startsWith("deleted_").hasSize(20);
    }
}
