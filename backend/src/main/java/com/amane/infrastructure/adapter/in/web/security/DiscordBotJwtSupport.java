package com.amane.infrastructure.adapter.in.web.security;

import java.util.Collection;
import java.util.Map;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Detects M2M service-account JWTs issued to the official Discord bot confidential client
 * (ROLE_DISCORD_BOT, scope bot:act-as — ADR-010).
 */
public final class DiscordBotJwtSupport {

    public static final String DISCORD_BOT_ROLE = "ROLE_DISCORD_BOT";
    public static final String BOT_ACT_AS_SCOPE = "bot:act-as";

    private DiscordBotJwtSupport() {
    }

    public static boolean isDiscordBotToken(Jwt jwt) {
        if (jwt == null) {
            return false;
        }
        Object realmAccess = jwt.getClaim("realm_access");
        if (realmAccess instanceof Map<?, ?> realmMap
                && containsRole(realmMap.get("roles"), DISCORD_BOT_ROLE)) {
            return true;
        }
        if (containsRole(jwt.getClaim("roles"), DISCORD_BOT_ROLE)) {
            return true;
        }
        Object scope = jwt.getClaim("scope");
        if (scope instanceof String scopeValue) {
            for (String token : scopeValue.trim().split("\\s+")) {
                if (BOT_ACT_AS_SCOPE.equals(token)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsRole(Object roles, String role) {
        if (roles instanceof Collection<?> collection) {
            for (Object element : collection) {
                if (role.equals(String.valueOf(element))) {
                    return true;
                }
            }
        }
        return false;
    }
}
