package com.selfutil.travelmanager.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code jwt.*} configuration namespace (layer: config) — the RS256 (asymmetric) key
 * pair and token lifetimes. user-service holds both keys since it signs (private) and also
 * verifies incoming access tokens on its own protected endpoints (public). trip-service and
 * gateway-service only ever verify, so they hold just the public key — see their own
 * {@code JwtProperties}. Both keys are RSA, DER-encoded (PKCS8 for the private key, X509 for the
 * public key) and base64'd to a single line for env-var storage. Consumed by
 * {@link com.selfutil.travelmanager.user.security.JwtTokenProvider} (key loading/signing) and
 * {@link com.selfutil.travelmanager.user.controller.AuthController} (refresh-token cookie max
 * age).
 *
 * @param privateKey                    {@code JWT_PRIVATE_KEY} env var — base64 PKCS8 DER RSA
 *                                       private key; must never be logged or exposed via any
 *                                       endpoint
 * @param publicKey                     {@code JWT_PUBLIC_KEY} env var — base64 X509 DER RSA
 *                                       public key; safe to share (also configured into
 *                                       trip-service/gateway-service for verification)
 * @param accessTokenExpirationMinutes  {@code JWT_ACCESS_TOKEN_EXPIRATION_MINUTES}; how long an
 *                                       issued access token remains valid — kept short (default
 *                                       30) since access tokens cannot be revoked before expiry
 *                                       (stateless JWT trade-off; see README "Trạng thái hiện tại")
 * @param refreshTokenExpirationDays    {@code JWT_REFRESH_TOKEN_EXPIRATION_DAYS}; both the TTL
 *                                       {@link com.selfutil.travelmanager.user.service.TokenService}
 *                                       sets on a refresh token in Redis, and the max age of the
 *                                       {@code refreshToken} httpOnly cookie
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        String privateKey,
        String publicKey,
        long accessTokenExpirationMinutes,
        long refreshTokenExpirationDays) {
}
