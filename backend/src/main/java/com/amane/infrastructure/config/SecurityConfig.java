package com.amane.infrastructure.config;

import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.infrastructure.adapter.in.web.security.AccountStatusFilter;
import com.amane.infrastructure.adapter.in.web.security.AmaneJwtValidator;
import com.amane.infrastructure.adapter.in.web.security.ProblemDetailSecurityHandler;
import com.amane.infrastructure.adapter.in.web.security.SocialRateLimitFilter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless OAuth2 Resource Server security configuration (ADR-007, RN-013..016).
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(AmaneSecurityProperties.class)
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticateUserUseCase authenticateUserUseCase,
            ProblemDetailSecurityHandler securityHandler,
            AmaneSecurityProperties securityProperties
    ) throws Exception {
        AccountStatusFilter accountStatusFilter = new AccountStatusFilter(
                authenticateUserUseCase,
                securityHandler,
                securityProperties
        );
        SocialRateLimitFilter socialRateLimitFilter = new SocialRateLimitFilter(securityHandler);

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource(securityProperties)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                )
                .authorizeHttpRequests(auth -> auth
                        // Public GUEST routes (ADR-007 §2.2, F-TRK-001, F-NOT-001)
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/animes",
                                "/api/v1/animes/*",
                                "/api/v1/animes/*/episodes",
                                "/api/v1/catalog/trending",
                                "/api/v1/catalog/seasonal",
                                "/api/v1/catalog/top",
                                "/api/v1/catalog/suggest",
                                "/api/v1/catalog/genres",
                                "/actuator/health",
                                "/actuator/info"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(securityHandler)
                        .accessDeniedHandler(securityHandler)
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(securityHandler)
                        .accessDeniedHandler(securityHandler)
                )
                .addFilterAfter(accountStatusFilter, BearerTokenAuthenticationFilter.class)
                .addFilterAfter(socialRateLimitFilter, AccountStatusFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AmaneSecurityProperties securityProperties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(securityProperties.getCors().getAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Accept-Language"));
        config.setExposedHeaders(List.of("Retry-After", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    @ConditionalOnMissingBean(JwtDecoder.class)
    @ConditionalOnProperty(prefix = "spring.security.oauth2.resourceserver.jwt", name = "issuer-uri")
    public JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuerUri,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri:}") String jwkSetUri,
            AmaneSecurityProperties securityProperties
    ) {
        NimbusJwtDecoder decoder = (jwkSetUri != null && !jwkSetUri.isBlank())
                ? NimbusJwtDecoder.withJwkSetUri(jwkSetUri.trim()).build()
                : JwtDecoders.fromIssuerLocation(issuerUri);
        OAuth2TokenValidator<Jwt> withIssuer = JwtValidators.createDefaultWithIssuer(issuerUri);
        OAuth2TokenValidator<Jwt> amaneValidator = new AmaneJwtValidator(
                securityProperties.getOidc().getAudience(),
                securityProperties.getOidc().isRequireEmailVerified()
        );
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(withIssuer, amaneValidator));
        return decoder;
    }
}
