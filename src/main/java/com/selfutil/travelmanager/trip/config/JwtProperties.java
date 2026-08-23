package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * trip-service never issues JWTs — it only verifies tokens issued by user-service, hence
 * only the RSA public key is needed here (RS256 asymmetric scheme, 2026-08-23 security fix —
 * docs/ARCHITECTURE.md §14). X509 DER-encoded, base64'd to a single line for env-var storage.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String publicKey) {
}
