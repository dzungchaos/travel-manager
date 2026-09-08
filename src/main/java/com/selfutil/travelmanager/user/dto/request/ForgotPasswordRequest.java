package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body (layer: dto) for {@code POST /api/v1/auth/forgot-password} — starts the no-OTP
 * reset flow (docs/CLAUDE.md §5): create a TTL-bound request and notify the admin via Telegram.
 *
 * @param phoneNumber the account to request a reset for; must belong to an existing user (see
 *                     {@code PasswordResetService.createResetRequest}, which throws
 *                     {@code UserNotFoundException} otherwise — this endpoint does not hide
 *                     whether a number is registered, unlike login's deliberately generic error)
 */
public record ForgotPasswordRequest(@NotBlank String phoneNumber) {
}
