package com.selfutil.travelmanager.user.dto.request;

/**
 * refreshToken is optional here (not {@code @NotBlank}) — since 2026-08-23, web clients send
 * it via an httpOnly cookie instead, and this whole request body may be entirely absent. Mobile
 * clients still send it in the body (no cookie support). AuthController resolves whichever
 * source is present, cookie taking priority, and rejects the request if neither has a value.
 */
public record RefreshTokenRequest(String refreshToken) {
}
