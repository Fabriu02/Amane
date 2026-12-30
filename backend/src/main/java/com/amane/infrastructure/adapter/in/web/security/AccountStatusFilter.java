package com.amane.infrastructure.adapter.in.web.security;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.User;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.infrastructure.config.AmaneSecurityProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolves the authenticated OIDC identity into an Amane User and enforces the
 * account lifecycle authorization matrix (ADR-007 §2.2, RN-014, RN-016, RN-020..021).
 * Also enforces Discord bot M2M delegation (ADR-010, F-BOT-001..004, RN-031).
 */
public class AccountStatusFilter extends OncePerRequestFilter {

    public static final String DISCORD_USER_ID_HEADER = "X-Discord-User-Id";
    public static final String DISCORD_BOT_AUTHENTICATED_ATTRIBUTE = "amane.discordBotAuthenticated";

    private static final Pattern SNOWFLAKE_PATTERN = Pattern.compile("^[0-9]{17,20}$");
    private static final String BOT_LINK_ENDPOINT = "/api/v1/bot/discord/link";

    private final AuthenticateUserUseCase authenticateUserUseCase;
    private final ProblemDetailSecurityHandler securityHandler;
    private final AmaneSecurityProperties securityProperties;

    public AccountStatusFilter(
            AuthenticateUserUseCase authenticateUserUseCase,
            ProblemDetailSecurityHandler securityHandler,
            AmaneSecurityProperties securityProperties
    ) {
        this.authenticateUserUseCase = authenticateUserUseCase;
        this.securityHandler = securityHandler;
        this.securityProperties = securityProperties;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth) || !jwtAuth.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        Jwt jwt = jwtAuth.getToken();
        if (DiscordBotJwtSupport.isDiscordBotToken(jwt)) {
            handleDiscordBotToken(request, response, filterChain);
            return;
        }

        // Ordinary end-user tokens may never impersonate a Discord user (ADR-010).
        String discordHeader = request.getHeader(DISCORD_USER_ID_HEADER);
        if (discordHeader != null && !discordHeader.isBlank()) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "FORBIDDEN_BOT_HEADER",
                    "Only the official Discord bot service may supply X-Discord-User-Id."
            );
            return;
        }
        if (request.getRequestURI().startsWith("/api/v1/bot/")) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "BOT_ROLE_REQUIRED",
                    "Endpoint restricted to official bot service account."
            );
            return;
        }

        if (securityProperties.getOidc().isRequireEmailVerified()
                && !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "EMAIL_NOT_VERIFIED",
                    "Email address must be verified by the identity provider."
            );
            return;
        }

        String authProvider = resolveProvider(jwt);
        String externalId = jwt.getSubject();
        String email = jwt.getClaimAsString("email");

        if (externalId == null || externalId.isBlank()) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "INVALID_TOKEN_SUBJECT",
                    "JWT token is missing a valid subject claim."
            );
            return;
        }

        User user;
        try {
            user = authenticateUserUseCase.authenticateOrProvision(authProvider, externalId, email);
        } catch (AccessDeniedDomainException ex) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    ex.getErrorCode(),
                    ex.getMessage()
            );
            return;
        }

        request.setAttribute(
                AuthenticatedUser.REQUEST_ATTRIBUTE,
                new AuthenticatedUser(user.getId(), user.getUsername(), user.getAccountStatus())
        );

        String method = request.getMethod();
        String path = request.getRequestURI();

        if (user.getAccountStatus() == AccountStatus.PENDING_ONBOARDING
                && !isAllowedDuringOnboarding(method, path)) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "ONBOARDING_REQUIRED",
                    "You must complete onboarding by choosing a username before accessing this resource."
            );
            return;
        }

        if (user.getAccountStatus() == AccountStatus.PENDING_DELETION
                && !isAllowedDuringPendingDeletion(method, path)) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "ACCOUNT_PENDING_DELETION",
                    "Your account is scheduled for deletion. Reactivate your account to regain access."
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void handleDiscordBotToken(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        request.setAttribute(DISCORD_BOT_AUTHENTICATED_ATTRIBUTE, Boolean.TRUE);

        String method = request.getMethod();
        String path = request.getRequestURI();
        if (HttpMethod.POST.matches(method) && BOT_LINK_ENDPOINT.equals(path)) {
            // The Discord user is still redeeming its ephemeral code; no delegated Amane user yet.
            filterChain.doFilter(request, response);
            return;
        }

        String discordUserId = request.getHeader(DISCORD_USER_ID_HEADER);
        if (discordUserId == null || !SNOWFLAKE_PATTERN.matcher(discordUserId.trim()).matches()) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.BAD_REQUEST,
                    "Bad Request",
                    "INVALID_DISCORD_USER_ID",
                    "X-Discord-User-Id header must be a valid Discord snowflake."
            );
            return;
        }

        Optional<User> linkedUser = authenticateUserUseCase.findUserByIdentity("discord", discordUserId.trim());
        if (linkedUser.isEmpty()) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "DISCORD_ACCOUNT_NOT_LINKED",
                    "Discord account is not linked to an active Amane profile."
            );
            return;
        }

        User user = linkedUser.get();
        if (user.getAccountStatus() == AccountStatus.DELETED) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "ACCOUNT_DELETED",
                    "This account has been permanently deleted."
            );
            return;
        }
        if (user.getAccountStatus() == AccountStatus.PENDING_ONBOARDING
                && !isAllowedDuringOnboarding(method, path)) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "ONBOARDING_REQUIRED",
                    "You must complete onboarding by choosing a username before accessing this resource."
            );
            return;
        }
        if (user.getAccountStatus() == AccountStatus.PENDING_DELETION
                && !isAllowedDuringPendingDeletion(method, path)) {
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Access Denied",
                    "ACCOUNT_PENDING_DELETION",
                    "Your account is scheduled for deletion. Reactivate your account to regain access."
            );
            return;
        }

        request.setAttribute(
                AuthenticatedUser.REQUEST_ATTRIBUTE,
                new AuthenticatedUser(user.getId(), user.getUsername(), user.getAccountStatus())
        );
        filterChain.doFilter(request, response);
    }

    private String resolveProvider(Jwt jwt) {
        String provider = jwt.getClaimAsString("identity_provider");
        if (provider != null && !provider.isBlank()) {
            String trimmed = provider.trim();
            return trimmed.length() <= 32 ? trimmed : trimmed.substring(0, 32);
        }
        if (jwt.getIssuer() != null) {
            String path = jwt.getIssuer().getPath();
            if (path != null && path.contains("/realms/")) {
                String realm = path.substring(path.lastIndexOf("/realms/") + 8).replaceAll("/+$", "");
                if (!realm.isBlank()) {
                    String slug = "oidc:" + realm;
                    return slug.length() <= 32 ? slug : slug.substring(0, 32);
                }
            }
            String host = jwt.getIssuer().getHost();
            if (host != null && !host.isBlank()) {
                String slug = "oidc:" + host;
                return slug.length() <= 32 ? slug : slug.substring(0, 32);
            }
        }
        return "oidc";
    }

    private boolean isAllowedDuringOnboarding(String method, String path) {
        return (HttpMethod.GET.matches(method) && "/api/v1/me".equals(path))
                || (HttpMethod.POST.matches(method) && "/api/v1/me/onboarding".equals(path))
                || (HttpMethod.POST.matches(method) && "/api/v1/auth/logout".equals(path));
    }

    private boolean isAllowedDuringPendingDeletion(String method, String path) {
        return (HttpMethod.GET.matches(method) && "/api/v1/me".equals(path))
                || (HttpMethod.POST.matches(method) && "/api/v1/me/reactivate".equals(path))
                || (HttpMethod.POST.matches(method) && "/api/v1/auth/logout".equals(path));
    }
}
