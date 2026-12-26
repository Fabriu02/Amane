package com.amane.infrastructure.adapter.in.web.social;

import com.amane.domain.port.in.notification.ManageNotificationUseCase;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.NotificationPageResponse;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.NotificationPreferencesDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for In-App Notifications and Opt-In Email Preferences (F-NTF-001..002).
 */
@RestController
@RequestMapping("/api/v1/me")
public class NotificationController {

    private final ManageNotificationUseCase notificationUseCase;

    public NotificationController(ManageNotificationUseCase notificationUseCase) {
        this.notificationUseCase = notificationUseCase;
    }

    @GetMapping("/notifications")
    public ResponseEntity<NotificationPageResponse> listNotifications(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        return ResponseEntity.ok(NotificationPageResponse.from(
                notificationUseCase.listNotifications(currentUser.userId(), unreadOnly, page, size)
        ));
    }

    @PatchMapping("/notifications/{notificationId}/read")
    public ResponseEntity<Void> markNotificationAsRead(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID notificationId
    ) {
        notificationUseCase.markAsRead(currentUser.userId(), notificationId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/notification-preferences")
    public ResponseEntity<NotificationPreferencesDto> getNotificationPreferences(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(NotificationPreferencesDto.from(
                notificationUseCase.getPreferences(currentUser.userId())
        ));
    }

    @PutMapping("/notification-preferences")
    public ResponseEntity<NotificationPreferencesDto> updateNotificationPreferences(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody NotificationPreferencesDto request
    ) {
        return ResponseEntity.ok(NotificationPreferencesDto.from(
                notificationUseCase.updatePreferences(
                        currentUser.userId(),
                        request.emailRecommendations(),
                        request.emailFriendRequests(),
                        request.emailSequels()
                )
        ));
    }
}
