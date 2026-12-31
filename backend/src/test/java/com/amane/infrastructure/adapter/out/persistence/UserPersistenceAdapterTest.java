package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.User;
import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import com.amane.domain.model.UserIdentity;
import com.amane.domain.model.Visibility;
import com.amane.domain.model.WatchStatus;
import com.amane.infrastructure.adapter.out.persistence.entity.NotificationPreferencesJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.UserIdentityJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.UserJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.NotificationPreferencesJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.UserIdentityJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.UserJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserPersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private UserJpaRepository userJpaRepository;
    private UserIdentityJpaRepository userIdentityJpaRepository;
    private NotificationPreferencesJpaRepository preferencesJpaRepository;
    private EntityManager entityManager;
    private UserPersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        userJpaRepository = mock(UserJpaRepository.class);
        userIdentityJpaRepository = mock(UserIdentityJpaRepository.class);
        preferencesJpaRepository = mock(NotificationPreferencesJpaRepository.class);
        entityManager = mock(EntityManager.class);
        adapter = new UserPersistenceAdapter(
                userJpaRepository,
                userIdentityJpaRepository,
                preferencesJpaRepository,
                entityManager
        );
    }

    @Test
    void savesAndLoadsUserIdentityAndPreferences() {
        UUID userId = UUID.randomUUID();
        User user = User.createPendingOnboarding(userId, "sakura@example.com", NOW);
        user.completeOnboarding("Sakura01");

        UserJpaEntity entity = new UserJpaEntity(
                userId, "Sakura01", "sakura@example.com", AccountStatus.ACTIVE, null,
                Visibility.PUBLIC, Visibility.PRIVATE, NOW, NOW, null
        );
        when(userJpaRepository.save(any(UserJpaEntity.class))).thenReturn(entity);
        when(userJpaRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(userJpaRepository.existsByUsernameIgnoreCase("Sakura01")).thenReturn(true);
        when(userJpaRepository.findByAccountStatusAndScheduledDeletionAtLessThanEqual(
                AccountStatus.PENDING_DELETION, NOW)).thenReturn(List.of(entity));

        User saved = adapter.save(user);
        assertThat(saved.getUsername()).isEqualTo("Sakura01");
        assertThat(adapter.findById(userId)).isPresent();
        assertThat(adapter.existsByUsernameIgnoreCase("Sakura01")).isTrue();
        assertThat(adapter.findPendingDeletionDueAtOrBefore(NOW)).hasSize(1);

        UUID identityId = UUID.randomUUID();
        UserIdentity identity = new UserIdentity(identityId, userId, "google", "sub-1", NOW);
        UserIdentityJpaEntity identityEntity = new UserIdentityJpaEntity(identityId, userId, "google", "sub-1", NOW);
        when(userIdentityJpaRepository.save(any(UserIdentityJpaEntity.class))).thenReturn(identityEntity);
        when(userIdentityJpaRepository.findByAuthProviderAndExternalId("google", "sub-1"))
                .thenReturn(Optional.of(identityEntity));

        assertThat(adapter.saveIdentity(identity).externalId()).isEqualTo("sub-1");
        assertThat(adapter.findByIdentity("google", "sub-1")).isPresent();

        when(userIdentityJpaRepository.findByUserIdAndAuthProvider(userId, "google"))
                .thenReturn(Optional.of(identityEntity));
        when(userIdentityJpaRepository.countByUserId(userId)).thenReturn(2L);
        assertThat(adapter.findIdentityByUserIdAndProvider(userId, "google")).isPresent();
        assertThat(adapter.findIdentity("google", "sub-1")).isPresent();
        assertThat(adapter.countIdentitiesByUserId(userId)).isEqualTo(2L);
        adapter.deleteIdentityByUserIdAndProvider(userId, "google");
        verify(userIdentityJpaRepository).deleteByUserIdAndAuthProvider(userId, "google");

        NotificationPreferences prefs = new NotificationPreferences(userId, true, false, true, NOW);
        NotificationPreferencesJpaEntity prefsEntity = new NotificationPreferencesJpaEntity(
                userId, true, false, true, NOW
        );
        when(preferencesJpaRepository.save(any(NotificationPreferencesJpaEntity.class))).thenReturn(prefsEntity);
        when(preferencesJpaRepository.findById(userId)).thenReturn(Optional.of(prefsEntity));

        assertThat(adapter.save(prefs).emailSequels()).isTrue();
        assertThat(adapter.findByUserId(userId)).isPresent();
    }

    @Test
    void mapsExportEntriesWithExternalIds() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter("userId", userId)).thenReturn(query);
        Object[] row = new Object[]{
                animeId,
                "Frieren",
                "154587",
                "52991",
                "COMPLETED",
                28,
                1,
                10,
                "Great show",
                Timestamp.from(NOW)
        };
        when(query.getResultList()).thenReturn(List.<Object[]>of(row));

        List<ExportedAnimeEntry> entries = adapter.findExportEntriesByUserId(userId);

        assertThat(entries).hasSize(1);
        ExportedAnimeEntry entry = entries.getFirst();
        assertThat(entry.animeId()).isEqualTo(animeId);
        assertThat(entry.canonicalTitle()).isEqualTo("Frieren");
        assertThat(entry.externalIds().anilistId()).isEqualTo("154587");
        assertThat(entry.externalIds().malId()).isEqualTo("52991");
        assertThat(entry.status()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(entry.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void purgePersonalDataExecutesAllCleanupStatements() {
        UUID userId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("userId"), eq(userId))).thenReturn(query);
        when(query.executeUpdate()).thenReturn(1);

        adapter.purgePersonalDataAndOrphans(userId);

        verify(entityManager, times(12)).createNativeQuery(anyString());
        verify(query, times(12)).executeUpdate();
    }

    @Test
    void mapsExportFavoritesOrderedForGdprExport() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter("userId", userId)).thenReturn(query);
        Object[] row = new Object[]{1, animeId, "Frieren", "154587", "52991"};
        when(query.getResultList()).thenReturn(List.<Object[]>of(row));

        var favorites = adapter.findExportFavoritesByUserId(userId);

        assertThat(favorites).hasSize(1);
        assertThat(favorites.getFirst().displayOrder()).isEqualTo(1);
        assertThat(favorites.getFirst().animeId()).isEqualTo(animeId);
        assertThat(favorites.getFirst().canonicalTitle()).isEqualTo("Frieren");
        assertThat(favorites.getFirst().externalIds().anilistId()).isEqualTo("154587");
        assertThat(favorites.getFirst().externalIds().malId()).isEqualTo("52991");
    }

    @Test
    void mapsExportEpisodeRatingsForGdprExport() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter("userId", userId)).thenReturn(query);
        Object[] row = new Object[]{animeId, "Frieren", 3, 9, Timestamp.from(NOW)};
        when(query.getResultList()).thenReturn(List.<Object[]>of(row));

        var ratings = adapter.findExportEpisodeRatingsByUserId(userId);

        assertThat(ratings).hasSize(1);
        assertThat(ratings.getFirst().animeId()).isEqualTo(animeId);
        assertThat(ratings.getFirst().canonicalTitle()).isEqualTo("Frieren");
        assertThat(ratings.getFirst().episodeNumber()).isEqualTo(3);
        assertThat(ratings.getFirst().score()).isEqualTo(9);
        assertThat(ratings.getFirst().updatedAt()).isEqualTo(NOW);
    }
}
