package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/**
 * Centralized CORS handling — the whole point of a Gateway is that clients only ever
 * talk to one origin (gateway-service/CLAUDE.md §1).
 *
 * Uses Spring's standalone {@link CorsFilter}, not a {@code WebMvcConfigurer} CORS mapping:
 * requests here are handled entirely by plain Servlet Filters (JwtAuthGlobalFilter,
 * ProxyForwardingFilter) that never reach a {@code @Controller}, so MVC-dispatch-based CORS
 * support would never actually run. Ordered before the JWT filter so CORS preflight
 * (OPTIONS, sent without an Authorization header) is never rejected as unauthenticated.
 */
@Configuration
public class CorsConfig {

    /**
     * Builds and registers the gateway-wide {@link CorsFilter}, called once by Spring during
     * context startup.
     *
     * <p>Registered at {@link FilterRegistrationBean#setOrder order} {@code 0} — before
     * {@code JwtAuthGlobalFilter} (order 1) and {@code ProxyForwardingFilter} (order 2) — so a
     * CORS preflight {@code OPTIONS} request (sent by browsers without an {@code Authorization}
     * header) is answered here and never reaches the JWT filter, where it would otherwise be
     * rejected as unauthenticated.
     *
     * @param corsProperties the configured origin allowlist (see {@link CorsProperties})
     * @return a {@link FilterRegistrationBean} wrapping a {@link CorsFilter} configured with
     *         {@code corsProperties}' allowlist, all standard REST methods, all request headers,
     *         and credentialed (cookie) requests allowed
     */
    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter(CorsProperties corsProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.copyOf(corsProperties.allowedOrigins()));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        // Required so the browser sends/accepts the httpOnly refresh-token cookie cross-origin
        // (2026-08-23 security fix — web-app's domain and the Gateway's are always different
        // origins here, e.g. *.vercel.app vs *.trycloudflare.com). Safe to combine with a
        // wildcard-free, explicit allowedOrigins list above — the browser rejects
        // Allow-Credentials with a wildcard Allow-Origin, which we never send.
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);

        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
        registration.setOrder(0);
        return registration;
    }
}
