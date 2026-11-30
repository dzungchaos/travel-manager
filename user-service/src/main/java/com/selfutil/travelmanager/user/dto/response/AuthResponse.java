package com.selfutil.travelmanager.user.dto.response;

/**
 * Response body (layer: dto) shared by {@code /auth/register}, {@code /auth/login}, and
 * {@code /auth/refresh}.
 *
 * @param accessToken  short-lived RS256 JWT (default 30 min —
 *                      {@code JwtProperties.accessTokenExpirationMinutes}), sent as
 *                      {@code Authorization: Bearer <accessToken>} on every protected request;
 *                      verified by this service, trip-service, and gateway-service using the
 *                      shared public key
 * @param refreshToken opaque random token (UUID), longer-lived (default 30 days —
 *                      {@code JwtProperties.refreshTokenExpirationDays}), used only to obtain a
 *                      new token pair via {@code /auth/refresh}; also delivered as an httpOnly
 *                      cookie by {@code AuthController} — see that class's Javadoc for why both
 *                      the body field and the cookie exist
 */
public record AuthResponse(String accessToken, String refreshToken) {
}
