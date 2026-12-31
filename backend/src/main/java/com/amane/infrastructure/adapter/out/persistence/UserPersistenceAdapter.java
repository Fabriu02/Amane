package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.User;
import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import com.amane.domain.model.UserDataExport.ExportedEpisodeRating;
import com.amane.domain.model.UserDataExport.ExportedFavoriteAnimeItem;
import com.amane.domain.model.UserIdentity;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.out.GdprPurgePort;
import com.amane.domain.port.out.NotificationPreferencesRepositoryPort;
import com.amane.domain.port.out.UserExportDataPort;
import com.amane.domain.port.out.UserRepositoryPort;
import com.amane.infrastructure.adapter.out.persistence.entity.NotificationPreferencesJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.UserIdentityJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.UserJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.NotificationPreferencesJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.UserIdentityJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.UserJpaRepository;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * JPA persistence adapter for users, identities, notification preferences, GDPR export, and GDPR purge (ADR-005).
 */
@Component
public class UserPersistenceAdapter implements
        UserRepositoryPort,
        NotificationPreferencesRepositoryPort,
        UserExportDataPort,
        GdprPurgePort {

    private final UserJpaRepository userJpaRepository;
    private final UserIdentityJpaRepository userIdentityJpaRepository;
    private final NotificationPreferencesJpaRepository notificationPreferencesJpaRepository;
    private final EntityManager entityManager;

    public UserPersistenceAdapter(
            UserJpaRepository userJpaRepository,
            UserIdentityJpaRepository userIdentityJpaRepository,
            NotificationPreferencesJpaRepository notificationPreferencesJpaRepository,
            EntityManager entityManager
    ) {
        this.userJpaRepository = userJpaRepository;
        this.userIdentityJpaRepository = userIdentityJpaRepository;
        this.notificationPreferencesJpaRepository = notificationPreferencesJpaRepository;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return userJpaRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<User> findByUsernameIgnoreCase(String username) {
        return userJpaRepository.findByUsernameIgnoreCase(username).map(this::toDomain);
    }

    @Override
    public Optional<User> findByIdentity(String authProvider, String externalId) {
        return userIdentityJpaRepository.findByAuthProviderAndExternalId(authProvider, externalId)
                .flatMap(identity -> userJpaRepository.findById(identity.getUserId()))
                .map(this::toDomain);
    }

    @Override
    public boolean existsByUsernameIgnoreCase(String username) {
        return userJpaRepository.existsByUsernameIgnoreCase(username);
    }

    @Override
    public User save(User user) {
        UserJpaEntity saved = userJpaRepository.save(toEntity(user));
        return toDomain(saved);
    }

    @Override
    public UserIdentity saveIdentity(UserIdentity identity) {
        UserIdentityJpaEntity entity = new UserIdentityJpaEntity(
                identity.id(),
                identity.userId(),
                identity.authProvider(),
                identity.externalId(),
                identity.linkedAt()
        );
        UserIdentityJpaEntity saved = userIdentityJpaRepository.save(entity);
        return toDomainIdentity(saved);
    }

    @Override
    public Optional<UserIdentity> findIdentityByUserIdAndProvider(UUID userId, String authProvider) {
        return userIdentityJpaRepository.findByUserIdAndAuthProvider(userId, authProvider)
                .map(this::toDomainIdentity);
    }

    @Override
    public Optional<UserIdentity> findIdentity(String authProvider, String externalId) {
        return userIdentityJpaRepository.findByAuthProviderAndExternalId(authProvider, externalId)
                .map(this::toDomainIdentity);
    }

    @Override
    public long countIdentitiesByUserId(UUID userId) {
        return userIdentityJpaRepository.countByUserId(userId);
    }

    @Override
    public void deleteIdentityByUserIdAndProvider(UUID userId, String authProvider) {
        userIdentityJpaRepository.deleteByUserIdAndAuthProvider(userId, authProvider);
        userIdentityJpaRepository.flush();
    }

    @Override
    public List<User> findPendingDeletionDueAtOrBefore(Instant cutoff) {
        return userJpaRepository
                .findByAccountStatusAndScheduledDeletionAtLessThanEqual(AccountStatus.PENDING_DELETION, cutoff)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<NotificationPreferences> findByUserId(UUID userId) {
        return notificationPreferencesJpaRepository.findById(userId)
                .map(entity -> new NotificationPreferences(
                        entity.getUserId(),
                        entity.isEmailRecommendations(),
                        entity.isEmailFriendRequests(),
                        entity.isEmailSequels(),
                        entity.getUpdatedAt()
                ));
    }

    @Override
    public NotificationPreferences save(NotificationPreferences preferences) {
        NotificationPreferencesJpaEntity entity = new NotificationPreferencesJpaEntity(
                preferences.userId(),
                preferences.emailRecommendations(),
                preferences.emailFriendRequests(),
                preferences.emailSequels(),
                preferences.updatedAt()
        );
        NotificationPreferencesJpaEntity saved = notificationPreferencesJpaRepository.save(entity);
        return new NotificationPreferences(
                saved.getUserId(),
                saved.isEmailRecommendations(),
                saved.isEmailFriendRequests(),
                saved.isEmailSequels(),
                saved.getUpdatedAt()
        );
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<ExportedAnimeEntry> findExportEntriesByUserId(UUID userId) {
        String sql = """
                SELECT
                    ae.anime_id,
                    a.canonical_title,
                    MAX(CASE WHEN ext.provider = 'ANILIST' THEN ext.external_id END) AS anilist_id,
                    MAX(CASE WHEN ext.provider = 'MAL' THEN ext.external_id END) AS mal_id,
                    ae.status,
                    ae.episodes_watched,
                    ae.rewatch_count,
                    ae.score,
                    ae.notes,
                    ae.updated_at
                FROM anime_entries ae
                JOIN animes a ON a.id = ae.anime_id
                LEFT JOIN anime_external_ids ext ON ext.anime_id = a.id
                WHERE ae.user_id = :userId
                GROUP BY ae.anime_id, a.canonical_title, ae.status, ae.episodes_watched,
                         ae.rewatch_count, ae.score, ae.notes, ae.updated_at
                ORDER BY ae.updated_at DESC
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .getResultList();

        return rows.stream().map(row -> new ExportedAnimeEntry(
                (UUID) row[0],
                (String) row[1],
                new ExternalIds((String) row[2], (String) row[3]),
                WatchStatus.valueOf((String) row[4]),
                ((Number) row[5]).intValue(),
                ((Number) row[6]).intValue(),
                row[7] == null ? null : ((Number) row[7]).intValue(),
                (String) row[8],
                toInstant(row[9])
        )).toList();
    }

    @Override
    public List<ExportedFavoriteAnimeItem> findExportFavoritesByUserId(UUID userId) {
        String sql = """
                SELECT
                    f.display_order,
                    f.anime_id,
                    a.canonical_title,
                    MAX(CASE WHEN ext.provider = 'ANILIST' THEN ext.external_id END) AS anilist_id,
                    MAX(CASE WHEN ext.provider = 'MAL' THEN ext.external_id END) AS mal_id
                FROM user_favorite_animes f
                JOIN animes a ON a.id = f.anime_id
                LEFT JOIN anime_external_ids ext ON ext.anime_id = a.id
                WHERE f.user_id = :userId
                GROUP BY f.display_order, f.anime_id, a.canonical_title
                ORDER BY f.display_order ASC
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .getResultList();
        if (rows == null) {
            return List.of();
        }
        return rows.stream().map(row -> new ExportedFavoriteAnimeItem(
                ((Number) row[0]).intValue(),
                (UUID) row[1],
                (String) row[2],
                new ExternalIds((String) row[3], (String) row[4])
        )).toList();
    }

    @Override
    public List<ExportedEpisodeRating> findExportEpisodeRatingsByUserId(UUID userId) {
        String sql = """
                SELECT r.anime_id, a.canonical_title, r.episode_number, r.score, r.updated_at
                FROM anime_episode_ratings r
                JOIN animes a ON a.id = r.anime_id
                WHERE r.user_id = :userId
                ORDER BY r.updated_at DESC
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .getResultList();
        if (rows == null) {
            return List.of();
        }
        return rows.stream().map(row -> new ExportedEpisodeRating(
                (UUID) row[0],
                (String) row[1],
                ((Number) row[2]).intValue(),
                ((Number) row[3]).intValue(),
                toInstant(row[4])
        )).toList();
    }

    @Override
    public void purgePersonalDataAndOrphans(UUID userId) {
        executeDelete("DELETE FROM discord_link_tokens WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM user_identities WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM notification_preferences WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM notifications WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM anime_episode_ratings WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM user_favorite_animes WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM anime_entries WHERE user_id = :userId", userId);
        executeDelete("DELETE FROM friendships WHERE requester_id = :userId OR addressee_id = :userId", userId);
        executeDelete("DELETE FROM user_blocks WHERE blocker_id = :userId OR blocked_id = :userId", userId);
        executeDelete(
                "DELETE FROM recommendations WHERE (sender_id = :userId OR recipient_id = :userId) AND status = 'PENDING'",
                userId
        );
        executeDelete("DELETE FROM recommendations WHERE recipient_id = :userId", userId);
        executeDelete("UPDATE recommendations SET sender_id = NULL WHERE sender_id = :userId", userId);
    }

    private void executeDelete(String sql, UUID userId) {
        entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .executeUpdate();
    }

    private Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        return Instant.parse(value.toString());
    }

    private UserIdentity toDomainIdentity(UserIdentityJpaEntity entity) {
        return new UserIdentity(
                entity.getId(),
                entity.getUserId(),
                entity.getAuthProvider(),
                entity.getExternalId(),
                entity.getLinkedAt()
        );
    }

    private User toDomain(UserJpaEntity entity) {
        return new User(
                entity.getId(),
                entity.getUsername(),
                entity.getEmail(),
                entity.getAccountStatus(),
                entity.getBio(),
                entity.getListVisibility(),
                entity.getNotesVisibility(),
                entity.getCreatedAt(),
                entity.getLastLoginAt(),
                entity.getScheduledDeletionAt()
        );
    }

    private UserJpaEntity toEntity(User user) {
        return new UserJpaEntity(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getAccountStatus(),
                user.getBio(),
                user.getListVisibility(),
                user.getNotesVisibility(),
                user.getCreatedAt(),
                user.getLastLoginAt(),
                user.getScheduledDeletionAt()
        );
    }
}
