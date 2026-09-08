package com.selfutil.travelmanager.user.dto.request;

/**
 * Request body (layer: dto) for {@code POST /api/v1/auth/refresh} and
 * {@code POST /api/v1/auth/logout}.
 *
 * @param refreshToken optional here (not {@code @NotBlank}) — since 2026-08-23, web clients send
 *                      it via an httpOnly cookie instead, and this whole request body may be
 *                      entirely absent. Mobile clients still send it in the body (no cookie
 *                      support in their HTTP client). {@code AuthController} resolves whichever
 *                      source is present, cookie taking priority, and rejects the request (for
 *                      {@code /refresh}; no-ops for {@code /logout}) if neither has a value.
 */
public record RefreshTokenRequest(String refreshToken) {
}
