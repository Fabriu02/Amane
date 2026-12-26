package com.amane.application.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.User;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.GdprPurgePort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GdprPurgeJobTest {

    private static final Instant NOW = Instant.parse("2026-12-26T03:00:00Z");

    private UserRepositoryPort userRepositoryPort;
    private GdprPurgePort gdprPurgePort;
    private GdprPurgeJob job;

    @BeforeEach
    void setUp() {
        userRepositoryPort = mock(UserRepositoryPort.class);
        gdprPurgePort = mock(GdprPurgePort.class);
        ClockPort clockPort = () -> NOW;
        job = new GdprPurgeJob(userRepositoryPort, gdprPurgePort, clockPort);
    }

    @Test
    void purgesExpiredAccountsAndAnonymizesUsers() {
        User dueUser = User.createPendingOnboarding(
                UUID.randomUUID(),
                "expired@example.com",
                NOW.minus(40, ChronoUnit.DAYS)
        );
        dueUser.completeOnboarding("ExpiredUser");
        dueUser.requestDeletion("ExpiredUser", NOW.minus(31, ChronoUnit.DAYS));

        when(userRepositoryPort.findPendingDeletionDueAtOrBefore(NOW)).thenReturn(List.of(dueUser));
        when(userRepositoryPort.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        int purged = job.purgeExpiredAccounts();

        assertThat(purged).isEqualTo(1);
        verify(gdprPurgePort).purgePersonalDataAndOrphans(dueUser.getId());
        verify(userRepositoryPort).save(dueUser);
        assertThat(dueUser.getAccountStatus()).isEqualTo(AccountStatus.DELETED);
        assertThat(dueUser.getEmail()).isNull();
        assertThat(dueUser.getUsername()).startsWith("deleted_");
    }

    @Test
    void returnsZeroWhenNoAccountsAreDue() {
        when(userRepositoryPort.findPendingDeletionDueAtOrBefore(NOW)).thenReturn(List.of());

        int purged = job.purgeExpiredAccounts();

        assertThat(purged).isZero();
        verify(gdprPurgePort, never()).purgePersonalDataAndOrphans(any());
    }
}
