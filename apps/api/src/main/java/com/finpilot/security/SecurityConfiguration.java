package com.finpilot.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Configuration
public class SecurityConfiguration {
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            BearerTokenResolver bearerTokenResolver,
            RateLimitFilter rateLimitFilter,
            @Value("${finpilot.web-origin:http://localhost:5173}") String webOrigins) throws Exception {
        List<String> allowedOrigins = parseOrigins(webOrigins);
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/favicon.svg", "/icons.svg").permitAll()
                        .requestMatchers("/api/v1/health", "/actuator/health",
                                "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(bearerTokenResolver)
                        .jwt(Customizer.withDefaults()))
                .addFilterBefore(new CookieOriginCheckFilter(allowedOrigins), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(rateLimitFilter, BearerTokenAuthenticationFilter.class)
                .build();
    }

    @Bean
    BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver headerResolver = new DefaultBearerTokenResolver();
        return request -> {
            String headerToken = headerResolver.resolve(request);
            if (headerToken != null && !headerToken.isBlank()) return headerToken;
            return SessionCookies.extract(request);
        };
    }

    @Bean
    RateLimitFilter rateLimitFilter(
            @Value("${finpilot.rate-limit.enabled:true}") boolean enabled,
            @Value("${finpilot.rate-limit.auth-per-minute:20}") int authPerMinute,
            @Value("${finpilot.rate-limit.assistant-per-minute:12}") int assistantPerMinute,
            @Value("${finpilot.rate-limit.copilot-per-minute:20}") int copilotPerMinute,
            @Value("${finpilot.rate-limit.trust-proxy:false}") boolean trustProxy) {
        return new RateLimitFilter(enabled, authPerMinute, assistantPerMinute, copilotPerMinute, trustProxy);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${finpilot.web-origin:http://localhost:5173}") String webOrigin) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(parseOrigins(webOrigin));
        configuration.setAllowCredentials(true);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setExposedHeaders(List.of("Location", "Retry-After"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    static List<String> parseOrigins(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .distinct()
                .toList();
    }

    /**
     * CSRF guard for cookie-authenticated state-changing requests: requires Origin (or Referer origin)
     * to match one of the explicitly configured allowed origins.
     */
    static final class CookieOriginCheckFilter extends OncePerRequestFilter {
        private final List<String> allowedOrigins;

        CookieOriginCheckFilter(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (SAFE_METHODS.contains(request.getMethod().toUpperCase(java.util.Locale.ROOT))) {
                chain.doFilter(request, response);
                return;
            }
            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
                chain.doFilter(request, response);
                return;
            }
            if (SessionCookies.extract(request) == null) {
                chain.doFilter(request, response);
                return;
            }
            String candidate = extractOrigin(request.getHeader(HttpHeaders.ORIGIN));
            if (candidate == null) candidate = extractOrigin(request.getHeader(HttpHeaders.REFERER));
            if (candidate == null || !allowedOrigins.contains(candidate)) {
                response.setStatus(HttpStatus.FORBIDDEN.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\","
                        + "\"detail\":\"Cross-origin cookie request rejected.\"}");
                return;
            }
            chain.doFilter(request, response);
        }

        private static String extractOrigin(String headerValue) {
            if (headerValue == null || headerValue.isBlank()) return null;
            try {
                URI uri = URI.create(headerValue.trim());
                if (uri.getScheme() == null || uri.getAuthority() == null) return null;
                return uri.getScheme() + "://" + uri.getAuthority();
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }
}
