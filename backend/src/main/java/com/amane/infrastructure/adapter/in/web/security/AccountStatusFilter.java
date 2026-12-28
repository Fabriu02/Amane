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
 */
public class AccountStatusFilter extends OncePerRequestFilter {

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
