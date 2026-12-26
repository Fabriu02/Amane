package com.amane.infrastructure.adapter.in.web.social;

import com.amane.domain.model.FriendshipFilter;
import com.amane.domain.model.RecommendationDirection;
import com.amane.domain.model.RecommendationStatus;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.social.ManageFriendshipUseCase;
import com.amane.domain.port.in.social.ManageRecommendationUseCase;
import com.amane.domain.port.in.social.ManageRecommendationUseCase.SendRecommendationCommand;
import com.amane.domain.port.in.social.ManageUserBlockUseCase;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.AcceptRecommendationRequest;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.BlockUserRequest;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.BlockedUserResponse;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.FriendshipPageResponse;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.FriendshipResponse;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.RecommendationPageResponse;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.RecommendationResponse;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.SendFriendRequest;
import com.amane.infrastructure.adapter.in.web.social.SocialDtos.SendRecommendationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for Friendships, Silent Blocks, and Recommendation Inbox (F-SOC-001..006).
 */
@RestController
@RequestMapping("/api/v1")
public class SocialController {

    private final ManageFriendshipUseCase friendshipUseCase;
    private final ManageUserBlockUseCase userBlockUseCase;
    private final ManageRecommendationUseCase recommendationUseCase;

    public SocialController(
            ManageFriendshipUseCase friendshipUseCase,
            ManageUserBlockUseCase userBlockUseCase,
            ManageRecommendationUseCase recommendationUseCase
    ) {
        this.friendshipUseCase = friendshipUseCase;
        this.userBlockUseCase = userBlockUseCase;
        this.recommendationUseCase = recommendationUseCase;
    }

    @GetMapping("/friendships")
    public ResponseEntity<FriendshipPageResponse> listFriendships(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "ACCEPTED") FriendshipFilter status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        return ResponseEntity.ok(FriendshipPageResponse.from(
                friendshipUseCase.listFriendships(currentUser.userId(), status, page, size)
        ));
    }

    @PostMapping("/friendships")
    public ResponseEntity<FriendshipResponse> sendFriendRequest(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody SendFriendRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(FriendshipResponse.from(
                friendshipUseCase.sendFriendRequest(currentUser.userId(), request.targetUsername())
        ));
    }

    @PostMapping("/friendships/{friendshipId}/accept")
    public ResponseEntity<FriendshipResponse> acceptFriendRequest(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID friendshipId
    ) {
        return ResponseEntity.ok(FriendshipResponse.from(
                friendshipUseCase.acceptFriendRequest(currentUser.userId(), friendshipId)
        ));
    }

    @PostMapping("/friendships/{friendshipId}/reject")
    public ResponseEntity<Void> rejectFriendRequest(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID friendshipId
    ) {
        friendshipUseCase.rejectFriendRequest(currentUser.userId(), friendshipId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/friendships/{friendshipId}")
    public ResponseEntity<Void> cancelOrDissolveFriendship(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID friendshipId
    ) {
        friendshipUseCase.cancelOrDissolveFriendship(currentUser.userId(), friendshipId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/blocks")
    public ResponseEntity<List<BlockedUserResponse>> listBlockedUsers(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        List<BlockedUserResponse> list = userBlockUseCase.listBlockedUsers(currentUser.userId()).stream()
                .map(BlockedUserResponse::from)
                .toList();
        return ResponseEntity.ok(list);
    }

    @PostMapping("/blocks")
    public ResponseEntity<Void> blockUser(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody BlockUserRequest request
    ) {
        userBlockUseCase.blockUser(currentUser.userId(), request.targetUsername());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/blocks/{blockedUserId}")
    public ResponseEntity<Void> unblockUser(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID blockedUserId
    ) {
        userBlockUseCase.unblockUser(currentUser.userId(), blockedUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/recommendations")
    public ResponseEntity<RecommendationPageResponse> getRecommendationInbox(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "RECEIVED") RecommendationDirection direction,
            @RequestParam(required = false) RecommendationStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        return ResponseEntity.ok(RecommendationPageResponse.from(
                recommendationUseCase.getInbox(currentUser.userId(), direction, status, page, size)
        ));
    }

    @PostMapping("/recommendations")
    public ResponseEntity<RecommendationResponse> sendRecommendation(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody SendRecommendationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(RecommendationResponse.from(
                recommendationUseCase.sendRecommendation(
                        currentUser.userId(),
                        new SendRecommendationCommand(
                                request.recipientUsername(),
                                request.animeId(),
                                request.reason(),
                                request.confirmIfDropped()
                        )
                )
        ));
    }

    @PostMapping("/recommendations/{recommendationId}/accept")
    public ResponseEntity<RecommendationResponse> acceptRecommendation(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID recommendationId,
            @RequestBody(required = false) AcceptRecommendationRequest request
    ) {
        WatchStatus targetStatus = request == null ? WatchStatus.PLANNING : request.targetStatus();
        return ResponseEntity.ok(RecommendationResponse.from(
                recommendationUseCase.acceptRecommendation(currentUser.userId(), recommendationId, targetStatus)
        ));
    }

    @PostMapping("/recommendations/{recommendationId}/dismiss")
    public ResponseEntity<Void> dismissRecommendation(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID recommendationId
    ) {
        recommendationUseCase.dismissRecommendation(currentUser.userId(), recommendationId);
        return ResponseEntity.noContent().build();
    }
}
