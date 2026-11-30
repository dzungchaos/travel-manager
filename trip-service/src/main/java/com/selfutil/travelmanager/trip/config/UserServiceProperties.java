package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Layer: config (dto). Binds the {@code user-service.*} configuration prefix, backed by the
 * {@code USER_SERVICE_BASE_URL} environment variable (see {@code application.yml}).
 *
 * @param baseUrl base URL of user-service for internal (non-Gateway) HTTP calls, e.g.
 *                {@code http://localhost:8281}
 */
@ConfigurationProperties(prefix = "user-service")
public record UserServiceProperties(String baseUrl) {
}
