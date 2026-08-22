package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The gateway never issues JWTs — it only verifies tokens issued by user-service. */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret) {
}
