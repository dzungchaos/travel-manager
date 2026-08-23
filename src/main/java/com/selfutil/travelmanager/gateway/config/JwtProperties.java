package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The gateway never issues JWTs — it only verifies tokens issued by user-service. RS256
 * asymmetric verification — only holds the public key (2026-08-23 security fix, see
 * user-service's JwtTokenProvider for the full rationale).
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String publicKey) {
}
