package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * trip-service never issues JWTs — it only verifies tokens issued by user-service,
 * hence only the shared signing secret is needed here.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret) {
}
