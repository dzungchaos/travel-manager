package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Config layer: the origin allowlist consumed by {@link CorsConfig} to build the gateway's single
 * centralized CORS filter. Bound from {@code cors.allowed-origins} (env
 * {@code CORS_ALLOWED_ORIGINS}, comma-separated in {@code application.yml}) — e.g.
 * {@code http://localhost:5173,http://localhost:3000} for web-app dev servers, or the deployed
 * web-app origin (Vercel/Cloudflare Tunnel) per environment.
 *
 * <p>Kept as an explicit allowlist rather than a wildcard ({@code *}) because
 * {@link CorsConfig#corsFilter} also sets {@code Access-Control-Allow-Credentials: true} (required
 * for the browser to send/receive the httpOnly refresh-token cookie, see README "Refresh-token
 * cookie flow") — browsers reject that combination with a wildcard origin, so a concrete list is
 * mandatory here, not just a convention.
 *
 * @param allowedOrigins exact origins (scheme + host + port, no path/trailing slash) permitted to
 *                        call this gateway cross-origin. Never {@code null} after construction —
 *                        the compact constructor below normalizes a missing/unset property to an
 *                        empty list so {@link CorsConfig} never has to null-check it.
 */
@ConfigurationProperties(prefix = "cors")
public record CorsProperties(List<String> allowedOrigins) {

    /**
     * Compact constructor: normalizes a {@code null} {@code allowedOrigins} (property entirely
     * unset) to an empty, immutable list, since {@link CorsConfig#corsFilter} passes this value
     * straight to {@link org.springframework.web.cors.CorsConfiguration#setAllowedOrigins}, which
     * does not tolerate {@code null}.
     */
    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : allowedOrigins;
    }
}
