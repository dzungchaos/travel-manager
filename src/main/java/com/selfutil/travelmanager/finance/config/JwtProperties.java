package com.selfutil.travelmanager.finance.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config layer: binds the {@code jwt.*} configuration prefix (see {@code application.yml}).
 * finance-service never issues JWTs — it only verifies tokens issued by user-service, hence only
 * the RSA public key is needed here (RS256 asymmetric scheme, 2026-08-23 security fix — see
 * {@code docs/ARCHITECTURE.md} §15).
 *
 * @param publicKey the RSA public key used to verify incoming access tokens: X.509 DER-encoded,
 *                  base64'd onto a single line for env-var storage (env var {@code
 *                  JWT_PUBLIC_KEY}). Must be byte-for-byte the same value user-service signs
 *                  with, or every request will be rejected as unauthenticated.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String publicKey) {
}
