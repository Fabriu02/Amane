package com.amane.infrastructure.adapter.in.web.auth;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.DiscordLinkStatus;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.IssuedDiscordLinkToken;
import com.amane.domain.port.in.auth.ManageDiscordLinkUseCase.RedeemedDiscordLink;
import com.amane.infrastructure.adapter.in.web.auth.DiscordIntegrationDtos.DiscordLinkRedeemResponse;
import com.amane.infrastructure.adapter.in.web.auth.DiscordIntegrationDtos.DiscordLinkStatusResponse;
import com.amane.infrastructure.adapter.in.web.auth.DiscordIntegrationDtos.DiscordLinkTokenResponse;
import com.amane.infrastructure.adapter.in.web.auth.DiscordIntegrationDtos.DiscordResolvedUserResponse;
import com.amane.infrastructure.adapter.in.web.auth.DiscordIntegrationDtos.RedeemDiscordLinkRequest;
import com.amane.infrastructure.adapter.in.web.security.AccountStatusFilter;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for Discord link status/token/unlink and official bot M2M endpoints
 * (F-BOT-001, F-BOT-003, RN-014, RN-031, ADR-010).
 */
@RestController
@RequestMapping("/api/v1")
public class DiscordIntegrationController {

    private final ManageDiscordLinkUseCase manageDiscordLinkUseCase;

    public DiscordIntegrationController(ManageDiscordLinkUseCase manageDiscordLinkUseCase) {
        this.manageDiscordLinkUseCase = manageDiscordLinkUseCase;
    }

    @GetMapping("/me/discord-link")
    public ResponseEntity<DiscordLinkStatusResponse> getDiscordLinkStatus(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        DiscordLinkStatus status = manageDiscordLinkUseCase.getDiscordLinkStatus(currentUser.userId());
        return ResponseEntity.ok(new DiscordLinkStatusResponse(
                status.linked(),
                status.discordUserId(),
                status.linkedAt()
        ));
    }

    @PostMapping("/me/discord-link/token")
    public ResponseEntity<DiscordLinkTokenResponse> generateDiscordLinkToken(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        IssuedDiscordLinkToken token = manageDiscordLinkUseCase.generateLinkToken(currentUser.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(new DiscordLinkTokenResponse(
                token.code(),
                token.expiresAt(),
                token.ttlSeconds()
        ));
    }

    @DeleteMapping("/me/discord-link")
    public ResponseEntity<Void> unlinkDiscordAccount(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        manageDiscordLinkUseCase.unlinkDiscordAccount(currentUser.userId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/bot/discord/link")
    public ResponseEntity<DiscordLinkRedeemResponse> redeemDiscordLinkToken(
            HttpServletRequest request,
            @Valid @RequestBody RedeemDiscordLinkRequest body
    ) {
        requireBotToken(request);
        RedeemedDiscordLink link = manageDiscordLinkUseCase.redeemLinkToken(
                body.code(),
                body.discordUserId()
        );
        return ResponseEntity.ok(new DiscordLinkRedeemResponse(
                link.userId(),
                link.username(),
                link.discordUserId(),
                link.linkedAt()
        ));
    }

    @GetMapping("/bot/discord/users/{discordUserId}")
    public ResponseEntity<DiscordResolvedUserResponse> resolveDiscordLinkedUser(
            HttpServletRequest request,
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable @Pattern(regexp = "^[0-9]{17,20}$") String discordUserId
    ) {
        requireBotToken(request);
        String username = manageDiscordLinkUseCase.resolveLinkedUsername(currentUser.userId(), discordUserId);
        return ResponseEntity.ok(new DiscordResolvedUserResponse(username));
    }

    private void requireBotToken(HttpServletRequest request) {
        if (!Boolean.TRUE.equals(request.getAttribute(AccountStatusFilter.DISCORD_BOT_AUTHENTICATED_ATTRIBUTE))) {
            throw new AccessDeniedDomainException(
                    "BOT_ROLE_REQUIRED",
                    "Endpoint restricted to official bot service account."
            );
        }
    }
}
