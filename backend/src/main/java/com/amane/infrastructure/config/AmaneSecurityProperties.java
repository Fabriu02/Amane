package com.amane.infrastructure.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security configuration properties for CORS and OIDC JWT validation (ADR-007).
 */
@ConfigurationProperties(prefix = "amane.security")
public class AmaneSecurityProperties {

    private Cors cors = new Cors();
    private Oidc oidc = new Oidc();

    public Cors getCors() {
        return cors;
    }

    public void setCors(Cors cors) {
        this.cors = cors;
    }

    public Oidc getOidc() {
        return oidc;
    }

    public void setOidc(Oidc oidc) {
        this.oidc = oidc;
    }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:3000", "http://localhost:5173");

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Oidc {
        private String audience = "";
        private boolean requireEmailVerified = true;

        public String getAudience() {
            return audience;
        }

        public void setAudience(String audience) {
            this.audience = audience;
        }

        public boolean isRequireEmailVerified() {
            return requireEmailVerified;
        }

        public void setRequireEmailVerified(boolean requireEmailVerified) {
            this.requireEmailVerified = requireEmailVerified;
        }
    }
}
