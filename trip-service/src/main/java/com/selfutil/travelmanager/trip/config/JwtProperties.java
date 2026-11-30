package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Layer: config (dto). Binds the {@code jwt.*} configuration prefix, backed by the
 * {@code JWT_PUBLIC_KEY} environment variable. trip-service never issues JWTs — it only
 * verifies tokens issued by user-service, hence only the RSA public key is needed here
 * (RS256 asymmetric scheme, 2026-08-23 security fix — docs/ARCHITECTURE.md §14). X509
 * DER-encoded, base64'd to a single line for env-var storage. Consumed by
 * {@link com.selfutil.travelmanager.trip.security.JwtTokenVerifier}.
 *
 * @param publicKey base64-encoded X509 DER RSA public key matching user-service's signing key
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String publicKey) {
}
