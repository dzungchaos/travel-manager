package com.selfutil.travelmanager.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RS256 (asymmetric) key pair — user-service holds both keys since it signs (private) and
 * also verifies incoming access tokens on its own protected endpoints (public). trip-service
 * and gateway-service only ever verify, so they hold just the public key — see their own
 * JwtProperties. Both keys are RSA, DER-encoded (PKCS8 for the private key, X509 for the
 * public key) and base64'd to a single line for env-var storage.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        String privateKey,
        String publicKey,
        long accessTokenExpirationMinutes,
        long refreshTokenExpirationDays) {
}
