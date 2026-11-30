package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config layer: the RS256 public key used by {@code JwtValidator} to verify access tokens.
 *
 * <p>The gateway never issues JWTs — it only verifies tokens issued by user-service. RS256
 * asymmetric verification — this gateway holds only the public key (2026-08-23 security fix, see
 * user-service's {@code JwtTokenProvider} for the full rationale): unlike the old shared HS256
 * secret, leaking this value cannot be used to forge a token, only to verify one, since signing
 * requires the private key that only user-service holds.
 *
 * @param publicKey RSA public key, X.509 {@code SubjectPublicKeyInfo} DER-encoded then
 *                  base64-encoded as a single line. Bound from {@code jwt.public-key} (env
 *                  {@code JWT_PUBLIC_KEY}), which must be set — there is no default — and must be
 *                  byte-for-byte the public counterpart of the private key user-service signs
 *                  access tokens with, or every request to a protected route will fail
 *                  verification and be rejected with 401 by {@code JwtAuthGlobalFilter}.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String publicKey) {
}
