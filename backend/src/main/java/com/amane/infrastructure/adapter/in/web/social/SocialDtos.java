package com.amane.infrastructure.adapter.in.web.social;

import com.amane.domain.model.FriendshipStatus;
import com.amane.domain.model.Notification;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.notification.ManageNotificationUseCase.NotificationPageResult;
import com.amane.domain.port.in.social.ManageFriendshipUseCase.FriendshipPageResult;
import com.amane.domain.port.in.social.ManageFriendshipUseCase.FriendshipView;
import com.amane.domain.port.in.social.ManageRecommendationUseCase.RecommendationPageResult;
import com.amane.domain.port.in.social.ManageRecommendationUseCase.RecommendationView;
import com.amane.domain.port.in.social.ManageUserBlockUseCase.BlockedUserView;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.AnimeSummaryResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * REST DTOs for Social, Blocks, Recommendations, and Notifications (openapi.yaml).
 */
public final class SocialDtos {

    private SocialDtos() {
    }

    public record SendFriendRequest(
            @NotBlank @Pattern(regexp = "^[a-zA-Z0-9]{3,20}$") String targetUsername
    ) {
    }

    public record FriendshipResponse(
            UUID id,
            UUID friendUserId,
            String friendUsername,
            FriendshipStatus status,
            Instant createdAt
    ) {
        public static FriendshipResponse from(FriendshipView view) {
            return new FriendshipResponse(
                    view.id(), view.friendUserId(), view.friendUsername(), view.status(), view.createdAt()
            );
        }
    }

    public record FriendshipPageResponse(
            List<FriendshipResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
        public static FriendshipPageResponse from(FriendshipPageResult result) {
            return new FriendshipPageResponse(
                    result.content().stream().map(FriendshipResponse::from).toList(),
                    result.page(), result.size(), result.totalElements(), result.totalPages()
            );
        }
    }

    public record BlockUserRequest(@NotBlank String targetUsername) {
    }

    public record BlockedUserResponse(UUID userId, String username, Instant blockedAt) {
        public static BlockedUserResponse from(BlockedUserView view) {
            return new BlockedUserResponse(view.userId(), view.username(), view.blockedAt());
        }
    }

    public record SendRecommendationRequest(
            @NotBlank String recipientUsername,
            @NotNull UUID animeId,
            @NotBlank @Size(min = 10, max = 280) String reason,
            boolean confirmIfDropped
    ) {
    }

    public record AcceptRecommendationRequest(WatchStatus targetStatus) {
    }

    public record RecommendationResponse(
            UUID id,
            String senderUsername,
            String recipientUsername,
            AnimeSummaryResponse anime,
            String reason,
            RecommendationStatus status,
            Instant sentAt
    ) {
        public static RecommendationResponse from(RecommendationView view) {
            return new RecommendationResponse(
                    view.id(),
                    view.senderUsername(),
                    view.recipientUsername(),
                    AnimeSummaryResponse.from(view.anime()),
                    view.reason(),
                    view.status(),
                    view.sentAt()
            );
        }
    }

    public record RecommendationPageResponse(
            List<RecommendationResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
        public static RecommendationPageResponse from(RecommendationPageResult result) {
            return new RecommendationPageResponse(
                    result.content().stream().map(RecommendationResponse::from).toList(),
                    result.page(), result.size(), result.totalElements(), result.totalPages()
            );
        }
    }

    public record NotificationItemResponse(
            UUID id,
            NotificationType type,
            String title,
            String message,
            String actionUrl,
            boolean read,
            Instant createdAt
    ) {
        public static NotificationItemResponse from(Notification n) {
            return new NotificationItemResponse(
                    n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getActionUrl(), n.isRead(), n.getCreatedAt()
            );
        }
    }

    public record NotificationPageResponse(
            List<NotificationItemResponse> content,
            long unreadCount,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
        public static NotificationPageResponse from(NotificationPageResult result) {
            return new NotificationPageResponse(
                    result.content().stream().map(NotificationItemResponse::from).toList(),
                    result.unreadCount(), result.page(), result.size(), result.totalElements(), result.totalPages()
            );
        }
    }

    public record NotificationPreferencesDto(
            boolean emailRecommendations,
            boolean emailFriendRequests,
            boolean emailSequels
    ) {
        public static NotificationPreferencesDto from(NotificationPreferences prefs) {
            return new NotificationPreferencesDto(
                    prefs.emailRecommendations(), prefs.emailFriendRequests(), prefs.emailSequels()
            );
        }
    }
}
